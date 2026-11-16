package com.backend.service;

import com.backend.dto.UserDtos.*;
import com.backend.entity.*;
import com.backend.enums.Role;
import com.backend.exception.ApiException;
import com.backend.repository.UserRepository;
import com.backend.security.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository repo;
    private final PasswordEncoder encoder;
    private final ActivityLogService logService;
    private final WorkspaceService workspaceService;
    private final JdbcTemplate jdbc;
    private final com.backend.repository.AuthTokenRepository tokens;
    private final AuditLogService audit;

    @Transactional(readOnly = true)
    public List<Res> directory(Long actorId) {
        requireUserManager(actorId);
        var memberships = jdbc.query("""
                SELECT m.user_id,t.name FROM iam_memberships m JOIN ten_tenants t ON t.id=m.tenant_id
                WHERE m.status='ACTIVE' AND t.status='ACTIVE'
                AND (m.expires_at IS NULL OR m.expires_at>=CURRENT_DATE) ORDER BY t.name
                """, (rs, row) -> java.util.Map.entry(rs.getLong(1), rs.getString(2)));
        var names = memberships.stream().collect(java.util.stream.Collectors.groupingBy(
                java.util.Map.Entry::getKey, java.util.stream.Collectors.mapping(java.util.Map.Entry::getValue, java.util.stream.Collectors.toList())));
        return repo.findAll().stream().filter(user -> user.getDeletedAt() == null).map(user -> Res.builder()
                .id(user.getId()).username(user.getUsername()).fullName(user.getFullName())
                .email(user.getEmail()).phone(user.getPhone()).role(user.getRole().name())
                .isActive(user.getIsActive()).workspaceNames(names.getOrDefault(user.getId(), List.of())).build()).toList();
    }

    @Transactional(readOnly = true)
    public List<Res> all(Long actorId) {
        requireUserManager(actorId);
        Long tenantId = requireTenantId();
        List<Long> memberIds = jdbc.query("""
                SELECT m.user_id FROM iam_memberships m
                JOIN users u ON u.id=m.user_id
                WHERE m.tenant_id=? AND m.status='ACTIVE'
                AND (m.expires_at IS NULL OR m.expires_at>=CURRENT_DATE) AND u.role<>'ADMIN'
                """, (rs, row) -> rs.getLong(1), tenantId);
        return repo.findAllById(memberIds).stream().map(this::toRes).toList();
    }

    @Transactional(readOnly = true)
    public Res byId(Long id, Long actorId) {
        requireUserManager(actorId);
        Long tenantId = requireTenantId();
        Integer isMember = jdbc.queryForObject("SELECT COUNT(*) FROM iam_memberships WHERE user_id=? AND tenant_id=? AND status='ACTIVE' AND (expires_at IS NULL OR expires_at>=CURRENT_DATE)", Integer.class, id, tenantId);
        if (isMember == null || isMember == 0) throw new ApiException(404, "User not found");
        return toRes(repo.findById(id).orElseThrow(() -> new ApiException(404, "User not found")));
    }

    @Transactional
    public Res create(CreateReq req, Long actorId) {
        requireUserManager(actorId);
        com.backend.validation.PasswordPolicy.validate(req.getPassword(), 8);
        String username = req.getUsername().trim();
        String email = req.getEmail() == null ? null : req.getEmail().trim();
        if (repo.existsByUsername(username))
            throw new ApiException(409, "Нэвтрэх нэр бүртгэлтэй байна.");
        if (!org.springframework.util.StringUtils.hasText(email)) email = null;
        else if (repo.existsByEmailIgnoreCase(email))
            throw new ApiException(409, "EMAIL_EXISTS");

        Long currentTenantId = requireTenantId();
        java.util.Set<Long> workspaceIds = new java.util.LinkedHashSet<>(req.getWorkspaceIds());
        if (!workspaceIds.contains(currentTenantId)) throw new ApiException(400, "CURRENT_WORKSPACE_MUST_BE_SELECTED");
        final Role userRole;
        try { userRole = Role.valueOf(req.getRole().trim().toUpperCase()); }
        catch (IllegalArgumentException e) { throw new ApiException(400, "INVALID_USER_ROLE"); }
        if (userRole == Role.ADMIN) throw new ApiException(400, "Платформын админыг байгууллагын ERP бүртгэлээр үүсгэх боломжгүй.");
        User u = User.builder()
                .username(username)
                .passwordHash(encoder.encode(req.getPassword()))
                .fullName(req.getFullName()).email(email).phone(req.getPhone())
                .role(userRole)
                .isActive(true)
                .createdBy(actorId)
                .build();
        User saved = repo.save(u);
        for (Long workspaceId : workspaceIds) {
            workspaceService.addNewUserToWorkspace(actorId, workspaceId, saved.getId(), req.getMembershipExpiresAt());
        }
        logService.logUserAudit(saved.getId(), actorId, "CREATE", null, saved);
        return toRes(saved);
    }

    @Transactional
    public Res update(Long id, UpdateReq req, Long actorId) {
        return toRes(updateAccount(id, req, actorId, false));
    }

    @Transactional
    public Res updatePlatform(Long id, UpdateReq req, Long actorId) {
        return platformRes(updateAccount(id, req, actorId, true));
    }

    private User updateAccount(Long id, UpdateReq req, Long actorId, boolean platform) {
        requireUserManager(actorId);
        if (!platform) requireMembership(id);
        User u = repo.findById(id).orElseThrow(() -> new ApiException(404, "User not found"));
        if (u.getDeletedAt() != null) throw new ApiException(404, "User not found");
        if (u.getRole() == Role.ADMIN || req.getRole() != null && "ADMIN".equalsIgnoreCase(req.getRole().trim())) throw new ApiException(403, "Платформын админы эрх ERP бүртгэлд хамаарахгүй.");
        boolean revokeSessions = (req.getPassword() != null && !req.getPassword().isBlank())
                || (req.getRole() != null && !req.getRole().equalsIgnoreCase(u.getRole().name()))
                || (req.getUsername() != null && !req.getUsername().trim().equals(u.getUsername()))
                || Boolean.FALSE.equals(req.getIsActive());
        if (id.equals(actorId) && req.getRole() != null && !req.getRole().equalsIgnoreCase(u.getRole().name())) {
            throw new ApiException(403, "SELF_ROLE_CHANGE_NOT_ALLOWED");
        }

        if (req.getUsername() != null && !req.getUsername().trim().isBlank()) {
            String username = req.getUsername().trim();
            if (!username.equals(u.getUsername()) && repo.existsByUsername(username))
                throw new ApiException(409, "USERNAME_EXISTS");
            u.setUsername(username);
        }
        if (req.getFullName() != null) u.setFullName(req.getFullName().trim());
        if (req.getEmail() != null) {
            String email = req.getEmail().trim();
            if (email.isBlank()) u.setEmail(null);
            else if (!email.equalsIgnoreCase(u.getEmail() == null ? "" : u.getEmail())
                    && repo.existsByEmailIgnoreCase(email)) {
                throw new ApiException(409, "EMAIL_EXISTS");
            } else {
                u.setEmail(email);
            }
        }
        if (req.getPhone() != null) u.setPhone(req.getPhone());
        if (req.getRole() != null) {
            try { u.setRole(Role.valueOf(req.getRole().trim().toUpperCase())); }
            catch (IllegalArgumentException e) { throw new ApiException(400, "INVALID_USER_ROLE"); }
        }
        if (req.getIsActive() != null) u.setIsActive(req.getIsActive());
        if (req.getPassword() != null && !req.getPassword().isBlank()) {
            com.backend.validation.PasswordPolicy.validate(req.getPassword(), 8);
            u.setPasswordHash(encoder.encode(req.getPassword()));
        }
        User saved = repo.save(u);
        if (revokeSessions) tokens.revokeAllByUser(id);
        if (platform) audit.record(null, actorId, "USER_UPDATED", "user", id.toString(), null);
        else logService.logUserAudit(saved.getId(), actorId, "UPDATE", null, saved);
        return saved;
    }

    @Transactional
    public void deletePlatform(Long id, Long actorId) {
        requireUserManager(actorId);
        if (id.equals(actorId)) throw new ApiException(403, "SELF_REMOVE_NOT_ALLOWED");
        User user = repo.findById(id).orElseThrow(() -> new ApiException(404, "User not found"));
        if (user.getDeletedAt() != null) throw new ApiException(404, "User not found");
        if (user.getRole() == Role.ADMIN) throw new ApiException(403, "PLATFORM_ADMIN_ACCOUNT_PROTECTED");
        user.setIsActive(false);
        user.setDeletedAt(java.time.LocalDateTime.now());
        repo.save(user);
        jdbc.update("UPDATE iam_memberships SET status='REMOVED' WHERE user_id=?", id);
        tokens.revokeAllByUser(id);
        audit.record(null, actorId, "USER_DELETED", "user", id.toString(), null);
    }

    private Res platformRes(User user) {
        var names = jdbc.query("""
                SELECT t.name FROM iam_memberships m JOIN ten_tenants t ON t.id=m.tenant_id
                WHERE m.user_id=? AND m.status='ACTIVE' AND t.status='ACTIVE'
                AND (m.expires_at IS NULL OR m.expires_at>=CURRENT_DATE) ORDER BY t.name
                """, (rs, row) -> rs.getString(1), user.getId());
        return Res.builder().id(user.getId()).username(user.getUsername()).fullName(user.getFullName())
                .email(user.getEmail()).phone(user.getPhone()).role(user.getRole().name())
                .isActive(user.getIsActive()).workspaceNames(names).build();
    }

    @Transactional
    public void delete(Long id, Long actorId) {
        requireUserManager(actorId);
        if (id.equals(actorId)) throw new ApiException(403, "SELF_REMOVE_NOT_ALLOWED");
        Long tenantId = requireMembership(id);
        User u = repo.findById(id).orElseThrow(() -> new ApiException(404, "User not found"));
        jdbc.update("UPDATE iam_memberships SET status='INACTIVE' WHERE user_id=? AND tenant_id=?", id, tenantId);
        logService.logUserAudit(u.getId(), actorId, "REMOVE_FROM_WORKSPACE", null, u);
    }

    private Res toRes(User u) {
        Long tenantId = requireTenantId();
        List<String> workspaceNames = jdbc.query("""
                SELECT t.name FROM iam_memberships m JOIN ten_tenants t ON t.id=m.tenant_id
                WHERE m.user_id=? AND m.tenant_id=? AND m.status='ACTIVE'
                AND (m.expires_at IS NULL OR m.expires_at>=CURRENT_DATE) AND t.status='ACTIVE'
                ORDER BY t.name
                """, (rs, row) -> rs.getString(1), u.getId(), tenantId);
        return Res.builder()
                .id(u.getId()).username(u.getUsername())
                .fullName(u.getFullName()).email(u.getEmail()).phone(u.getPhone())
                .role(u.getRole().name())
                .workspaceNames(workspaceNames)
                .isActive(u.getIsActive())
                .build();
    }

    private Long requireMembership(Long userId) {
        Long tenantId = requireTenantId();
        Integer member = jdbc.queryForObject("SELECT COUNT(*) FROM iam_memberships WHERE user_id=? AND tenant_id=? AND status='ACTIVE' AND (expires_at IS NULL OR expires_at>=CURRENT_DATE)", Integer.class, userId, tenantId);
        if (member == null || member == 0) throw new ApiException(404, "User not found");
        return tenantId;
    }

    private void requireUserManager(Long actorId) {
        String actorRole = jdbc.query(
                "SELECT role FROM users WHERE id=? AND is_active=TRUE",
                rs -> rs.next() ? rs.getString(1) : null,
                actorId);
        if ("ADMIN".equals(actorRole)) return;
        throw new ApiException(403, "ADMIN_ONLY");
    }

    private Long requireTenantId() {
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null) throw new ApiException(400, "WORKSPACE_SELECTION_REQUIRED");
        return tenantId;
    }
}
