package com.backend.service;

import com.backend.dto.WorkspaceDtos.CreateWorkspaceRequest;
import com.backend.dto.WorkspaceDtos.WorkspaceResponse;
import com.backend.dto.WorkspaceDtos.WorkspaceMemberResponse;
import com.backend.exception.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.time.LocalDate;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class WorkspaceService {
    private final JdbcTemplate jdbc;
    private final ModuleCatalogService modules;
    private final AuditLogService audit;
    @Value("${app.upload.workspace-dir:./uploads/workspaces}") private String workspaceUploadDir;

    public String resolveMemberRole(Long workspaceId, String requestedRole, boolean allowOwner) {
        String type = jdbc.query("SELECT type FROM ten_tenants WHERE id=? AND status='ACTIVE'",
                rs -> rs.next() ? rs.getString(1) : null, workspaceId);
        if (type == null) throw new ApiException(404, "WORKSPACE_NOT_FOUND");
        boolean organization = "ORGANIZATION".equals(type);
        String role = requestedRole == null ? "" : requestedRole.trim().toUpperCase(Locale.ROOT);
        if (role.isEmpty() || "MEMBER".equals(role)) return organization ? "ORG_MEMBER" : "CLUB_MEMBER";
        boolean valid = organization ? Set.of("ORG_MEMBER", "ORG_ADMIN", "HR_MANAGER", "FINANCE_MANAGER").contains(role)
                : Set.of("CLUB_MEMBER", "CLUB_ADMIN").contains(role);
        if (allowOwner && role.equals(organization ? "ORG_OWNER" : "CLUB_OWNER")) valid = true;
        if (!valid) throw new ApiException(400, "INVALID_WORKSPACE_MEMBER_ROLE");
        return role;
    }

    public List<WorkspaceMemberResponse> listActiveMembers(Long workspaceId) {
        return jdbc.query("""
                SELECT u.id, u.full_name, u.email, m.role, m.status, m.expires_at,
                       u.username,u.phone,m.department_id,d.name AS department_name,m.position
                FROM iam_memberships m JOIN users u ON u.id=m.user_id
                LEFT JOIN org_departments d ON d.id=m.department_id AND d.tenant_id=m.tenant_id
                WHERE m.tenant_id=? AND m.status='ACTIVE' AND (m.expires_at IS NULL OR m.expires_at>=CURRENT_DATE)
                  AND u.is_active=TRUE AND u.role <> 'ADMIN' AND m.role NOT IN ('PLATFORM_ADMIN','SUPER_ADMIN')
                ORDER BY u.full_name, u.email
                """, (rs, row) -> new WorkspaceMemberResponse(
                rs.getLong("id"), rs.getString("full_name"), rs.getString("email"),
                rs.getString("role"), rs.getString("status"), rs.getDate("expires_at") == null ? null : rs.getDate("expires_at").toLocalDate(),
                rs.getString("username"),rs.getString("phone"),rs.getObject("department_id", Long.class),rs.getString("department_name"),rs.getString("position")), workspaceId);
    }

    public List<WorkspaceMemberResponse> listMembers(Long actorId, Long workspaceId) {
        ensureCanManageMembers(actorId, workspaceId);
        return listActiveMembers(workspaceId);
    }

    @Transactional
    public WorkspaceMemberResponse addMember(Long actorId, Long workspaceId, String email, String requestedRole, LocalDate expiresAt) {
        ensureCanManageMembers(actorId, workspaceId);
        var users = jdbc.query("SELECT id, full_name, email, is_active, role FROM users WHERE LOWER(email)=LOWER(?)",
                (rs, row) -> new Object[]{rs.getLong("id"), rs.getString("full_name"), rs.getString("email"), rs.getBoolean("is_active"), rs.getString("role")}, email.trim());
        if (users.isEmpty()) throw new ApiException(404, "USER_NOT_FOUND: Бүртгэлтэй хэрэглэгчийн имэйл оруулна уу.");
        Object[] user = users.get(0);
        Long userId = (Long) user[0];
        if (!(Boolean) user[3]) throw new ApiException(400, "USER_ACCOUNT_INACTIVE");
        if ("ADMIN".equals(user[4])) throw new ApiException(400, "Платформын админыг байгууллага, клубын гишүүнээр нэмэх боломжгүй.");
        String role = resolveMemberRole(workspaceId, requestedRole, false);
        Integer membershipCount = jdbc.queryForObject("SELECT COUNT(*) FROM iam_memberships WHERE user_id=? AND tenant_id=?", Integer.class, userId, workspaceId);
        if (membershipCount != null && membershipCount > 0) {
            Integer active = jdbc.queryForObject("SELECT COUNT(*) FROM iam_memberships WHERE user_id=? AND tenant_id=? AND status='ACTIVE' AND (expires_at IS NULL OR expires_at>=CURRENT_DATE)", Integer.class, userId, workspaceId);
            if (active != null && active > 0) throw new ApiException(409, "USER_ALREADY_MEMBER");
            jdbc.update("UPDATE iam_memberships SET role=?, status='ACTIVE', expires_at=? WHERE user_id=? AND tenant_id=?", role, expiresAt, userId, workspaceId);
        } else {
            jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status,expires_at,work_role) VALUES(?,?,?,'ACTIVE',?,?)", userId, workspaceId, role, expiresAt, user[4]);
        }
        return new WorkspaceMemberResponse(userId, (String) user[1], (String) user[2], role, "ACTIVE", expiresAt);
    }

    @Transactional
    public WorkspaceMemberResponse updateMember(Long actorId, Long workspaceId, Long memberUserId, String role, LocalDate expiresAt) {
        ensureCanManageMembers(actorId, workspaceId);
        if (role == null || role.isBlank()) throw new ApiException(400, "INVALID_WORKSPACE_MEMBER_ROLE");
        String allowedRole = resolveMemberRole(workspaceId, role, false);
        String currentRole = jdbc.query("SELECT role FROM iam_memberships WHERE user_id=? AND tenant_id=? AND status='ACTIVE'",
                rs -> rs.next() ? rs.getString(1) : null, memberUserId, workspaceId);
        if ("ORG_OWNER".equals(currentRole) || "CLUB_OWNER".equals(currentRole)) {
            throw new ApiException(403, "WORKSPACE_OWNER_CANNOT_BE_UPDATED");
        }
        Integer updated = jdbc.update("""
                UPDATE iam_memberships SET role=?, expires_at=? 
                WHERE user_id=? AND tenant_id=? AND status='ACTIVE'
                """, allowedRole, expiresAt, memberUserId, workspaceId);
        if (updated == null || updated == 0) throw new ApiException(404, "WORKSPACE_MEMBER_NOT_FOUND");
        audit.record(workspaceId, actorId, "WORKSPACE_MEMBER_UPDATED", "workspace_member", memberUserId.toString(), allowedRole);
        return jdbc.queryForObject("""
                SELECT u.id, u.full_name, u.email, m.role, m.status, m.expires_at
                FROM users u JOIN iam_memberships m ON m.user_id=u.id
                WHERE u.id=? AND m.tenant_id=? AND m.status='ACTIVE'
                """, (rs, row) -> new WorkspaceMemberResponse(rs.getLong(1), rs.getString(2),
                rs.getString(3), rs.getString(4), rs.getString(5),
                rs.getDate(6) == null ? null : rs.getDate(6).toLocalDate()), memberUserId, workspaceId);
    }

    @Transactional
    public void removeMember(Long actorId, Long workspaceId, Long memberUserId) {
        ensureCanManageMembers(actorId, workspaceId);
        String memberRole = jdbc.query("""
                SELECT role FROM iam_memberships
                WHERE user_id=? AND tenant_id=? AND status='ACTIVE'
                """, rs -> rs.next() ? rs.getString(1) : null, memberUserId, workspaceId);
        if ("ORG_OWNER".equals(memberRole) || "CLUB_OWNER".equals(memberRole)) {
            throw new ApiException(403, "WORKSPACE_OWNER_CANNOT_BE_REMOVED");
        }
        Integer updated = jdbc.update("UPDATE iam_memberships SET status='REMOVED' WHERE user_id=? AND tenant_id=? AND status='ACTIVE'",
                memberUserId, workspaceId);
        if (updated == null || updated == 0) throw new ApiException(404, "WORKSPACE_MEMBER_NOT_FOUND");
        audit.record(workspaceId, actorId, "WORKSPACE_MEMBER_REMOVED", "workspace_member", memberUserId.toString(), null);
    }

    @Transactional
    public void addNewUserToWorkspace(Long actorId, Long workspaceId, Long userId, LocalDate expiresAt) {
        ensureCanManageMembers(actorId, workspaceId);
        Integer userActive = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE id=? AND is_active=TRUE", Integer.class, userId);
        if (userActive == null || userActive == 0) throw new ApiException(404, "USER_NOT_FOUND");

        String workspaceType = jdbc.query("SELECT type FROM ten_tenants WHERE id=? AND status='ACTIVE'",
                rs -> rs.next() ? rs.getString(1) : null, workspaceId);
        if (workspaceType == null) throw new ApiException(404, "WORKSPACE_NOT_FOUND");
        String role = "ORGANIZATION".equals(workspaceType) ? "ORG_MEMBER" : "CLUB_MEMBER";

        Integer membershipCount = jdbc.queryForObject("SELECT COUNT(*) FROM iam_memberships WHERE user_id=? AND tenant_id=?", Integer.class, userId, workspaceId);
        if (membershipCount != null && membershipCount > 0) {
            Integer active = jdbc.queryForObject("SELECT COUNT(*) FROM iam_memberships WHERE user_id=? AND tenant_id=? AND status='ACTIVE' AND (expires_at IS NULL OR expires_at>=CURRENT_DATE)", Integer.class, userId, workspaceId);
            if (active != null && active > 0) throw new ApiException(409, "USER_ALREADY_MEMBER");
            jdbc.update("UPDATE iam_memberships SET role=?, status='ACTIVE', expires_at=? WHERE user_id=? AND tenant_id=?", role, expiresAt, userId, workspaceId);
        } else {
            String initialWorkRole = jdbc.queryForObject("SELECT CASE WHEN role='ADMIN' THEN 'MEMBER' ELSE role END FROM users WHERE id=?", String.class, userId);
            jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status,expires_at,work_role) VALUES(?,?,?,'ACTIVE',?,?)", userId, workspaceId, role, expiresAt, initialWorkRole);
        }
    }

    public void ensureCanManageMembers(Long actorId, Long workspaceId) {
        String platformRole = jdbc.query("SELECT role FROM users WHERE id=? AND is_active=TRUE",
                rs -> rs.next() ? rs.getString(1) : null, actorId);
        if (platformRole == null) throw new ApiException(403, "ACCOUNT_INACTIVE");
        Integer activeWorkspace = jdbc.queryForObject("SELECT COUNT(*) FROM ten_tenants WHERE id=? AND status='ACTIVE'", Integer.class, workspaceId);
        if (activeWorkspace == null || activeWorkspace == 0) throw new ApiException(404, "WORKSPACE_NOT_FOUND");
        if ("ADMIN".equals(platformRole)) return;
        Integer exists = jdbc.queryForObject("""
                SELECT COUNT(*) FROM iam_memberships m JOIN ten_tenants t ON t.id=m.tenant_id
                WHERE m.user_id=? AND m.tenant_id=? AND m.status='ACTIVE' AND (m.expires_at IS NULL OR m.expires_at>=CURRENT_DATE) AND t.status='ACTIVE'
                AND (UPPER(m.role) IN ('ORG_OWNER','ORG_ADMIN','CLUB_OWNER','CLUB_ADMIN') OR m.work_role='DIRECTOR')
                """, Integer.class, actorId, workspaceId);
        if (exists == null || exists == 0) {
            throw new ApiException(403, "WORKSPACE_OWNER_OR_ADMIN_REQUIRED");
        }
    }

    @Transactional
    public void delete(Long actorId, Long workspaceId) {
        String actorRole = jdbc.query("SELECT role FROM users WHERE id=? AND is_active=TRUE",
                rs -> rs.next() ? rs.getString(1) : null, actorId);
        if (!"ADMIN".equals(actorRole)) throw new ApiException(403, "PLATFORM_ADMIN_REQUIRED");
        // Retain related records and audit history while removing all access to the workspace.
        int updated = jdbc.update("UPDATE ten_tenants SET status='DELETED' WHERE id=? AND status='ACTIVE'", workspaceId);
        if (updated == 0) throw new ApiException(404, "WORKSPACE_NOT_FOUND");
        jdbc.update("UPDATE iam_memberships SET status='REMOVED' WHERE tenant_id=? AND status='ACTIVE'", workspaceId);
        audit.record(workspaceId, actorId, "TENANT_DELETED", "workspace", workspaceId.toString(), null);
    }

    public List<WorkspaceResponse> listForUser(Long userId) {
        String platformRole = jdbc.query("SELECT role FROM users WHERE id=? AND is_active=TRUE",
                rs -> rs.next() ? rs.getString(1) : null, userId);
        if ("ADMIN".equals(platformRole)) {
            return jdbc.query("""
                    SELECT t.id, t.public_id, t.name, t.logo_url, t.slug, t.type,
                           t.parent_tenant_id, 'PLATFORM_ADMIN' AS role
                    FROM ten_tenants t
                    WHERE t.status='ACTIVE'
                    ORDER BY t.name
                    """, (rs, n) -> new WorkspaceResponse(
                    rs.getLong("id"), rs.getString("public_id"), rs.getString("name"),
                    rs.getString("logo_url"), rs.getString("slug"), rs.getString("type"),
                    (Long) rs.getObject("parent_tenant_id"), rs.getString("role"))).stream().map(this::withFeatures).toList();
        }
        return jdbc.query("""
                SELECT DISTINCT t.id, t.public_id, t.name, t.logo_url, t.slug, t.type, t.parent_tenant_id,
                       direct.role AS role
                FROM ten_tenants t
                LEFT JOIN iam_memberships direct ON direct.tenant_id=t.id AND direct.user_id=? AND direct.status='ACTIVE'
                  AND (direct.expires_at IS NULL OR direct.expires_at>=CURRENT_DATE)
                WHERE t.status='ACTIVE' AND
                  direct.user_id IS NOT NULL
                ORDER BY t.name
                """, (rs, n) -> new WorkspaceResponse(
                rs.getLong("id"), rs.getString("public_id"), rs.getString("name"), rs.getString("logo_url"),
                rs.getString("slug"), rs.getString("type"),
                (Long) rs.getObject("parent_tenant_id"), rs.getString("role")), userId).stream().map(this::withFeatures).map(workspace -> withWorkRole(workspace, userId)).toList();
    }

    private WorkspaceResponse withFeatures(WorkspaceResponse workspace) {
        return new WorkspaceResponse(workspace.id(), workspace.publicId(), workspace.name(), workspace.logoUrl(),
                workspace.slug(), workspace.type(), workspace.parentTenantId(), workspace.role(), modules.enabledFeatureCodes(workspace.id()), workspace.workRole());
    }

    private WorkspaceResponse withWorkRole(WorkspaceResponse workspace, Long userId) {
        String role = jdbc.query("SELECT work_role FROM iam_memberships WHERE tenant_id=? AND user_id=?",
                rs -> rs.next() ? rs.getString(1) : "MEMBER", workspace.id(), userId);
        return new WorkspaceResponse(workspace.id(), workspace.publicId(), workspace.name(), workspace.logoUrl(),
                workspace.slug(), workspace.type(), workspace.parentTenantId(), workspace.role(), workspace.moduleCodes(), role);
    }

    public List<WorkspaceResponse> listDirectory(Long userId) {
        String platformRole = jdbc.query("SELECT role FROM users WHERE id=? AND is_active=TRUE", rs -> rs.next() ? rs.getString(1) : null, userId);
        if (!"ADMIN".equals(platformRole)) return listForUser(userId);
        return jdbc.query("""
                SELECT t.id, t.public_id, t.name, t.logo_url, t.slug, t.type, t.parent_tenant_id, m.role
                FROM ten_tenants t
                LEFT JOIN iam_memberships m ON m.tenant_id=t.id AND m.user_id=? AND m.status='ACTIVE' AND (m.expires_at IS NULL OR m.expires_at>=CURRENT_DATE)
                WHERE t.status='ACTIVE'
                ORDER BY t.type, t.name
                """, (rs, n) -> new WorkspaceResponse(
                rs.getLong("id"), rs.getString("public_id"), rs.getString("name"), rs.getString("logo_url"),
                rs.getString("slug"), rs.getString("type"),
                (Long) rs.getObject("parent_tenant_id"), rs.getString("role")), userId);
    }

    public WorkspaceResponse switchTo(Long userId, Long workspaceId) {
        String platformRole = jdbc.query("SELECT role FROM users WHERE id=? AND is_active=TRUE",
                rs -> rs.next() ? rs.getString(1) : null, userId);
        if ("ADMIN".equals(platformRole)) {
            var matches = jdbc.query("""
                    SELECT t.id, t.public_id, t.name, t.logo_url, t.slug, t.type,
                           t.parent_tenant_id, 'PLATFORM_ADMIN' AS role
                    FROM ten_tenants t
                    WHERE t.id=? AND t.status='ACTIVE'
                    """, (rs, row) -> new WorkspaceResponse(rs.getLong("id"), rs.getString("public_id"),
                    rs.getString("name"), rs.getString("logo_url"), rs.getString("slug"), rs.getString("type"),
                    (Long) rs.getObject("parent_tenant_id"), rs.getString("role")), workspaceId);
            if (matches.isEmpty()) throw new ApiException(403, "WORKSPACE_NOT_FOUND");
            return matches.get(0);
        }
        var matches = jdbc.query("""
                SELECT t.id, t.public_id, t.name, t.logo_url, t.slug, t.type, t.parent_tenant_id, m.role
                FROM ten_tenants t JOIN iam_memberships m ON m.tenant_id=t.id
                WHERE t.id=? AND t.status='ACTIVE' AND m.user_id=? AND m.status='ACTIVE'
                AND (m.expires_at IS NULL OR m.expires_at>=CURRENT_DATE)
                """, (rs, row) -> new WorkspaceResponse(rs.getLong("id"), rs.getString("public_id"),
                rs.getString("name"), rs.getString("logo_url"), rs.getString("slug"), rs.getString("type"),
                (Long) rs.getObject("parent_tenant_id"), rs.getString("role")), workspaceId, userId);
        if (matches.isEmpty()) throw new ApiException(403, "ACTIVE_WORKSPACE_MEMBERSHIP_REQUIRED");
        return withWorkRole(withFeatures(matches.get(0)), userId);
    }

    @Transactional
    public WorkspaceResponse create(Long userId, CreateWorkspaceRequest request, MultipartFile logo) throws IOException {
        var selectedModules = modules.validateSelection(request.moduleCodes());
        if (logo == null || logo.isEmpty()) throw new ApiException(400, "LOGO_REQUIRED");
        if (logo.getSize() > 5 * 1024 * 1024) throw new ApiException(400, "LOGO_TOO_LARGE_MAX_5MB");
        String ext = extension(logo.getOriginalFilename());
        String mime = logo.getContentType() == null ? "" : logo.getContentType().toLowerCase(Locale.ROOT);
        if (!Set.of("png", "jpg", "jpeg", "webp", "gif").contains(ext)
                || !Set.of("image/png", "image/jpeg", "image/webp", "image/gif").contains(mime))
            throw new ApiException(400, "LOGO_MUST_BE_AN_IMAGE");
        String type = request.type().toUpperCase(Locale.ROOT);
        Long parent = request.parentTenantId();
        if (parent != null) {
            throw new ApiException(400, "CLUB_MUST_BE_STANDALONE");
        }
        String slug = slug(request.slug() == null || request.slug().isBlank() ? request.name() : request.slug());
        Integer collision = jdbc.queryForObject("SELECT COUNT(*) FROM ten_tenants WHERE slug=?", Integer.class, slug);
        if (collision != null && collision > 0) slug = slug.substring(0, Math.min(slug.length(), 71)) + "-" + UUID.randomUUID().toString().substring(0, 8);
        String logoFile = UUID.randomUUID() + "." + ("jpeg".equals(ext) ? "jpg" : ext);
        Path logoDir = Paths.get(workspaceUploadDir);
        Files.createDirectories(logoDir);
        Path logoPath = logoDir.resolve(logoFile);
        try (var input = logo.getInputStream()) {
            Files.copy(input, logoPath);
        } catch (IOException error) {
            try { Files.deleteIfExists(logoPath); }
            catch (IOException cleanupError) { error.addSuppressed(cleanupError); }
            throw error;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        try { Files.deleteIfExists(logoPath); }
                        catch (IOException error) { log.warn("Could not remove rolled-back workspace logo {}", logoFile); }
                    }
                }
            });
        }
        jdbc.update("INSERT INTO ten_tenants(public_id,name,logo_url,slug,type,parent_tenant_id,status) VALUES(?,?,?,?,?,?,'ACTIVE')",
                UUID.randomUUID().toString(), request.name().trim(), logoFile, slug, type, parent);
        Long id = jdbc.queryForObject("SELECT id FROM ten_tenants WHERE slug=?", Long.class, slug);
        String ownerRole = "ORGANIZATION".equals(type) ? "ORG_OWNER" : "CLUB_OWNER";
        boolean platformAdmin = "ADMIN".equals(jdbc.query("SELECT role FROM users WHERE id=?", rs -> rs.next() ? rs.getString(1) : null, userId));
        if (!platformAdmin) jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status,work_role) SELECT ?,?,?,'ACTIVE',role FROM users WHERE id=?", userId, id, ownerRole, userId);
        if ("ORGANIZATION".equals(type)) {
            jdbc.update("INSERT INTO ten_organization_profiles(tenant_id) VALUES(?)", id);
        } else {
            jdbc.update("INSERT INTO ten_club_profiles(tenant_id,president_user_id) VALUES(?,?)", id, platformAdmin ? null : userId);
        }
        modules.enableSelectedModules(id, selectedModules);
        audit.record(id, userId, "TENANT_CREATED", type.toLowerCase(Locale.ROOT), String.valueOf(id), slug);
        return new WorkspaceResponse(id, jdbc.queryForObject("SELECT public_id FROM ten_tenants WHERE id=?", String.class, id),
                request.name().trim(), logoFile, slug, type, parent, platformAdmin ? "PLATFORM_ADMIN" : ownerRole);
    }

    public WorkspaceResponse findBySlug(Long userId, String slug) {
        var matches = jdbc.query("""
                SELECT t.id, t.public_id, t.name, t.logo_url, t.slug, t.type, t.parent_tenant_id
                FROM ten_tenants t WHERE t.slug=? AND t.status='ACTIVE'
                """, (rs, row) -> new Object[]{rs.getLong("id"), rs.getString("public_id"), rs.getString("name"),
                rs.getString("logo_url"), rs.getString("slug"), rs.getString("type"), rs.getObject("parent_tenant_id")}, slug);
        if (matches.isEmpty()) throw new ApiException(404, "WORKSPACE_NOT_FOUND");
        Object[] tenant = matches.get(0);
        Long tenantId = (Long) tenant[0];
        String role = jdbc.query("SELECT role FROM users WHERE id=? AND is_active=TRUE",
                rs -> rs.next() ? rs.getString(1) : null, userId);
        String membershipRole = "ADMIN".equals(role) ? "PLATFORM_ADMIN" : jdbc.query("""
                SELECT m.role FROM iam_memberships m
                WHERE m.user_id=? AND m.tenant_id=? AND m.status='ACTIVE'
                  AND (m.expires_at IS NULL OR m.expires_at>=CURRENT_DATE)
                """, rs -> rs.next() ? rs.getString(1) : null, userId, tenantId);
        if (membershipRole == null) throw new ApiException(403, "ACTIVE_WORKSPACE_MEMBERSHIP_REQUIRED");
        return new WorkspaceResponse(tenantId, (String) tenant[1], (String) tenant[2], (String) tenant[3],
                (String) tenant[4], (String) tenant[5], (Long) tenant[6], membershipRole);
    }

    @Transactional
    public WorkspaceResponse createWithoutLogo(Long userId, CreateWorkspaceRequest request) {
        var selectedModules = modules.validateSelection(request.moduleCodes());
        String type = request.type().toUpperCase(Locale.ROOT);
        if (request.parentTenantId() != null) {
            throw new ApiException(400, "CLUB_MUST_BE_STANDALONE");
        }
        Long parent = null;
        String slug = slug(request.slug() == null || request.slug().isBlank() ? request.name() : request.slug());
        Integer collision = jdbc.queryForObject("SELECT COUNT(*) FROM ten_tenants WHERE slug=?", Integer.class, slug);
        if (collision != null && collision > 0) slug = slug.substring(0, Math.min(slug.length(), 71)) + "-" + UUID.randomUUID().toString().substring(0, 8);
        jdbc.update("INSERT INTO ten_tenants(public_id,name,slug,type,parent_tenant_id,status,logo_url) VALUES(?,?,?,?,?,'ACTIVE','')",
                UUID.randomUUID().toString(), request.name().trim(), slug, type, parent);
        Long id = jdbc.queryForObject("SELECT id FROM ten_tenants WHERE slug=?", Long.class, slug);
        String ownerRole = "ORGANIZATION".equals(type) ? "ORG_OWNER" : "CLUB_OWNER";
        boolean platformAdmin = "ADMIN".equals(jdbc.query("SELECT role FROM users WHERE id=?", rs -> rs.next() ? rs.getString(1) : null, userId));
        if (!platformAdmin) jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status,work_role) SELECT ?,?,?,'ACTIVE',role FROM users WHERE id=?", userId, id, ownerRole, userId);
        if ("ORGANIZATION".equals(type)) {
            jdbc.update("INSERT INTO ten_organization_profiles(tenant_id) VALUES(?)", id);
        } else {
            jdbc.update("INSERT INTO ten_club_profiles(tenant_id,president_user_id) VALUES(?,?)", id, platformAdmin ? null : userId);
        }
        modules.enableSelectedModules(id, selectedModules);
        return new WorkspaceResponse(id, jdbc.queryForObject("SELECT public_id FROM ten_tenants WHERE id=?", String.class, id),
                request.name().trim(), null, slug, type, parent, platformAdmin ? "PLATFORM_ADMIN" : ownerRole);
    }

    public void updateOrganizationProfile(Long tenantId, String registrationNumber, String industry, String address, String phone) {
        jdbc.update("""
                UPDATE ten_organization_profiles
                SET registration_number=?, industry=?, address=?, phone=?
                WHERE tenant_id=?
                """, registrationNumber, industry, address, phone, tenantId);
    }

    public void updateClubProfile(Long tenantId, String category, String description, Long presidentUserId) {
        jdbc.update("""
                UPDATE ten_club_profiles SET category=?, description=?, president_user_id=? WHERE tenant_id=?
                """, category, description, presidentUserId, tenantId);
    }

    public byte[] readLogo(String fileName) throws IOException {
        if (fileName == null || !fileName.matches("[0-9a-fA-F-]{36}\\.(png|jpg|webp|gif)")) throw new ApiException(404, "Logo not found");
        Path root = Paths.get(workspaceUploadDir).toAbsolutePath().normalize();
        Path path = root.resolve(fileName).normalize();
        if (!path.startsWith(root)) throw new ApiException(404, "Logo not found");
        if (!Files.isRegularFile(path)) throw new ApiException(404, "Logo not found");
        if (!path.toRealPath().startsWith(root.toRealPath())) throw new ApiException(404, "Logo not found");
        return Files.readAllBytes(path);
    }

    private static String extension(String filename) {
        if (filename == null || !filename.contains(".")) return "";
        return filename.substring(filename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }

    private static String slug(String value) {
        String ascii = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String result = ascii.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (result.isBlank()) result = "workspace";
        return result.length() > 80 ? result.substring(0, 80).replaceAll("-$", "") : result;
    }
}
