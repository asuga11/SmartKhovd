package com.backend.service;

import com.backend.dto.WorkspaceDtos.CreateWorkspaceMemberRequest;
import com.backend.dto.WorkspaceDtos.WorkspaceMemberResponse;
import com.backend.dto.WorkspaceDtos.MemberProfileRequest;
import com.backend.dto.WorkspaceDtos.MemberProfileResponse;
import com.backend.dto.WorkspaceDtos.EmploymentResponse;
import com.backend.entity.User;
import com.backend.enums.Role;
import com.backend.exception.ApiException;
import com.backend.repository.UserRepository;
import com.backend.repository.AuthTokenRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.List;

@Service
@RequiredArgsConstructor
public class WorkspaceMemberService {
    private final WorkspaceService workspaces;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AuditLogService audit;
    private final JdbcTemplate jdbc;
    private final AuthTokenRepository tokens;

    private void requireProfileManager(Long actorId, Long workspaceId) {
        User actor = users.findById(actorId).orElseThrow(() -> new ApiException(403, "FORBIDDEN"));
        if (actor.getRole() == Role.ADMIN) throw new ApiException(403, "Админ Хэрэглэгч хэсгийг ашиглана уу.");
        workspaces.ensureCanManageMembers(actorId, workspaceId);
    }

    private static boolean isOwner(String role) {
        return "ORG_OWNER".equals(role) || "CLUB_OWNER".equals(role);
    }

    public List<MemberProfileResponse> profiles(Long actorId, Long workspaceId) {
        requireProfileManager(actorId, workspaceId);
        return jdbc.query("""
                SELECT u.id,u.username,u.full_name,u.email,u.phone,m.work_role AS platform_role,
                       m.role AS membership_role,m.status,m.expires_at,t.name AS workspace_name,
                       m.department_id,d.name AS department_name,m.position
                FROM iam_memberships m JOIN users u ON u.id=m.user_id JOIN ten_tenants t ON t.id=m.tenant_id
                LEFT JOIN org_departments d ON d.id=m.department_id AND d.tenant_id=m.tenant_id
                WHERE m.tenant_id=? AND m.status<>'REMOVED' AND u.role<>'ADMIN' AND u.is_active=TRUE
                AND m.role NOT IN ('PLATFORM_ADMIN','SUPER_ADMIN') ORDER BY u.full_name,u.username
                """, (rs, row) -> new MemberProfileResponse(rs.getLong("id"), rs.getString("username"),
                rs.getString("full_name"), rs.getString("email"), rs.getString("phone"), rs.getString("platform_role"),
                "ACTIVE".equals(rs.getString("status")), rs.getDate("expires_at") == null ? null : rs.getDate("expires_at").toLocalDate(),
                rs.getString("membership_role"), isOwner(rs.getString("membership_role")), List.of(rs.getString("workspace_name")),
                rs.getObject("department_id", Long.class), rs.getString("department_name"), rs.getString("position")), workspaceId);
    }

    public EmploymentResponse employment(Long actorId, Long workspaceId) {
        workspaces.switchTo(actorId, workspaceId);
        return jdbc.query("""
                SELECT m.department_id,d.name AS department_name,m.position FROM iam_memberships m
                LEFT JOIN org_departments d ON d.id=m.department_id AND d.tenant_id=m.tenant_id
                WHERE m.user_id=? AND m.tenant_id=? AND m.status='ACTIVE'
                AND (m.expires_at IS NULL OR m.expires_at>=CURRENT_DATE)
                """, rs -> rs.next() ? new EmploymentResponse(rs.getObject("department_id", Long.class),
                rs.getString("department_name"), rs.getString("position")) : new EmploymentResponse(null, null, null), actorId, workspaceId);
    }

    private void saveEmployment(Long workspaceId, Long userId, Long departmentId, String position) {
        if (departmentId != null) {
            Integer found = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM org_departments d WHERE d.id=? AND d.tenant_id=?
                    AND (d.is_active=TRUE OR EXISTS (
                        SELECT 1 FROM iam_memberships m WHERE m.tenant_id=d.tenant_id AND m.user_id=? AND m.department_id=d.id
                    ))
                    """, Integer.class, departmentId, workspaceId, userId);
            if (found == null || found == 0) throw new ApiException(400, "Энэ байгууллагын идэвхтэй хэлтсээс сонгоно уу.");
        }
        jdbc.update("UPDATE iam_memberships SET department_id=?,position=? WHERE user_id=? AND tenant_id=?",
                departmentId, position == null || position.isBlank() ? null : position.trim(), userId, workspaceId);
    }

    private void validatePassword(String password) {
        com.backend.validation.PasswordPolicy.validate(password, 8);
    }

    private Role memberRole(String value) {
        try {
            Role role = Role.valueOf(value.toUpperCase(Locale.ROOT));
            if (role != Role.ADMIN) return role;
        } catch (IllegalArgumentException ignored) {}
        throw new ApiException(400, "Админаас бусад эрх сонгоно уу.");
    }

    @Transactional
    public MemberProfileResponse updateProfile(Long actorId, Long workspaceId, Long userId, MemberProfileRequest request) {
        requireProfileManager(actorId, workspaceId);
        MemberProfileResponse previous = profiles(actorId, workspaceId).stream().filter(member -> member.id().equals(userId))
                .findFirst().orElseThrow(() -> new ApiException(404, "Гишүүн олдсонгүй."));
        if (previous.protectedMember()) throw new ApiException(403, "WORKSPACE_OWNER_CANNOT_BE_UPDATED");
        User user = users.findById(userId).orElseThrow(() -> new ApiException(404, "Гишүүн олдсонгүй."));
        Role role = memberRole(request.role());
        if (userId.equals(actorId) && (!role.name().equals(previous.role()) || Boolean.FALSE.equals(request.isActive()))) {
            throw new ApiException(403, "Өөрийн эрх болон идэвхтэй төлөвийг өөрчлөх боломжгүй.");
        }
        String username = request.username().trim();
        if (!username.equals(user.getUsername()) && users.existsByUsername(username)) throw new ApiException(409, "Нэвтрэх нэр бүртгэлтэй байна.");
        String email = request.email() == null || request.email().isBlank() ? null : request.email().trim().toLowerCase(Locale.ROOT);
        if (email != null && !email.equalsIgnoreCase(user.getEmail() == null ? "" : user.getEmail())
                && users.existsByEmailIgnoreCase(email)) throw new ApiException(409, "Имэйл бүртгэлтэй байна.");
        boolean credentialsChanged = !username.equals(user.getUsername());
        if (request.password() != null && !request.password().isBlank()) {
            validatePassword(request.password());
            user.setPasswordHash(encoder.encode(request.password()));
            credentialsChanged = true;
        }
        user.setUsername(username); user.setFullName(request.fullName().trim()); user.setEmail(email);
        user.setPhone(request.phone() == null ? null : request.phone().trim());
        users.saveAndFlush(user);
        saveEmployment(workspaceId, userId, request.departmentId(), request.position());
        jdbc.update("UPDATE iam_memberships SET status=?,expires_at=?,work_role=? WHERE user_id=? AND tenant_id=?",
                request.isActive() == null ? (previous.isActive() ? "ACTIVE" : "INACTIVE") : (request.isActive() ? "ACTIVE" : "INACTIVE"),
                request.membershipExpiresAt(), role.name(), userId, workspaceId);
        if (credentialsChanged) tokens.revokeAllByUser(userId);
        audit.record(workspaceId, actorId, "MEMBER_PROFILE_UPDATED", "workspace_member", userId.toString(), "workRole=" + role.name());
        return profiles(actorId, workspaceId).stream().filter(member -> member.id().equals(userId)).findFirst().orElseThrow();
    }

    @Transactional
    public WorkspaceMemberResponse create(Long actorId, Long workspaceId, CreateWorkspaceMemberRequest request) {
        workspaces.ensureCanManageMembers(actorId, workspaceId);
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String username = request.username() == null || request.username().isBlank() ? email : request.username().trim();
        if (users.existsByUsername(email) || users.existsByEmailIgnoreCase(email)) {
            throw new ApiException(409, "Энэ имэйлээр хэрэглэгч бүртгэлтэй байна. Өөр имэйл оруулна уу.");
        }
        if (users.existsByUsername(username)) throw new ApiException(409, "Нэвтрэх нэр бүртгэлтэй байна.");
        validatePassword(request.password());
        Role role = request.platformRole() == null ? Role.MEMBER : memberRole(request.platformRole());
        User user = users.save(User.builder().username(username).email(email)
                .fullName(request.fullName().trim())
                .phone(request.phone() == null ? null : request.phone().trim())
                .passwordHash(encoder.encode(request.password()))
                .role(role).isActive(true).createdBy(actorId).build());
        WorkspaceMemberResponse member = workspaces.addMember(actorId, workspaceId, email,
                request.role(), request.expiresAt());
        saveEmployment(workspaceId, user.getId(), request.departmentId(), request.position());
        audit.record(workspaceId, actorId, "WORKSPACE_MEMBER_CREATED", "workspace_member",
                user.getId().toString(), null);
        return member;
    }
}
