package com.backend.service;

import com.backend.exception.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class TenantAccessService {
    private static final Set<String> OWNER_ADMIN_ROLES = Set.of(
            "ORG_OWNER", "ORG_ADMIN", "CLUB_OWNER", "CLUB_ADMIN", "PLATFORM_ADMIN", "SUPER_ADMIN");

    private final JdbcTemplate jdbc;

    public String workRole(Long userId, Long tenantId) {
        return jdbc.query("""
                SELECT m.work_role FROM iam_memberships m
                JOIN users u ON u.id=m.user_id AND u.is_active=TRUE AND u.role<>'ADMIN'
                JOIN ten_tenants t ON t.id=m.tenant_id AND t.status='ACTIVE'
                WHERE m.user_id=? AND m.tenant_id=? AND m.status='ACTIVE'
                  AND (m.expires_at IS NULL OR m.expires_at>=CURRENT_DATE)
                """, rs -> rs.next() ? rs.getString(1) : null, userId, tenantId);
    }

    public boolean isPlatformAdmin(Long userId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE id=? AND is_active=TRUE AND role='ADMIN'",
                Integer.class, userId);
        return count != null && count > 0;
    }

    public String membershipRole(Long userId, Long tenantId) {
        if (isPlatformAdmin(userId)) return "PLATFORM_ADMIN";
        String direct = jdbc.query("""
                SELECT m.role FROM iam_memberships m JOIN ten_tenants t ON t.id=m.tenant_id
                JOIN users u ON u.id=m.user_id AND u.is_active=TRUE
                WHERE m.user_id=? AND m.tenant_id=? AND m.status='ACTIVE'
                  AND (m.expires_at IS NULL OR m.expires_at>=CURRENT_DATE) AND t.status='ACTIVE'
                """, rs -> rs.next() ? rs.getString(1) : null, userId, tenantId);
        return direct;
    }

    public void requireActiveMembership(Long userId, Long tenantId) {
        if (membershipRole(userId, tenantId) == null) {
            throw new ApiException(403, "ACTIVE_WORKSPACE_MEMBERSHIP_REQUIRED");
        }
    }

    public void requireOwnerOrAdmin(Long userId, Long tenantId) {
        String role = membershipRole(userId, tenantId);
        if (role == null || !OWNER_ADMIN_ROLES.contains(role)) {
            throw new ApiException(403, "WORKSPACE_OWNER_OR_ADMIN_REQUIRED");
        }
    }

    public List<String> permissions(Long userId, Long tenantId) {
        String role = membershipRole(userId, tenantId);
        if (role == null) return List.of();
        if ("PLATFORM_ADMIN".equals(role) || "SUPER_ADMIN".equals(role)) {
            return jdbc.query("SELECT code FROM iam_permissions ORDER BY code", (rs, row) -> rs.getString(1));
        }
        String mapped = switch (role) {
            case "ORG_MEMBER", "CLUB_MEMBER" -> "MEMBER";
            default -> role;
        };
        return jdbc.query("""
                SELECT DISTINCT p.code
                FROM iam_roles r
                JOIN iam_role_permissions rp ON rp.role_id=r.id
                JOIN iam_permissions p ON p.id=rp.permission_id
                WHERE r.tenant_id IS NULL AND r.code=?
                ORDER BY p.code
                """, (rs, row) -> rs.getString(1), mapped);
    }

    public void requirePermission(Long userId, Long tenantId, String permissionCode) {
        if (isPlatformAdmin(userId)) return;
        List<String> granted = permissions(userId, tenantId);
        if (!granted.contains(permissionCode)) {
            throw new ApiException(403, "PERMISSION_DENIED");
        }
    }

}
