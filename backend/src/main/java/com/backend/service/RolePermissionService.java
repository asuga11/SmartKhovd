package com.backend.service;

import com.backend.dto.ErpCoreDtos.RoleResponse;
import com.backend.dto.ErpCoreDtos.UpdateRolePermissionsRequest;
import com.backend.exception.ApiException;
import com.backend.security.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RolePermissionService {
    private final JdbcTemplate jdbc;
    private final TenantAccessService access;
    private final AuditLogService audit;

    public List<RoleResponse> list(Long actorId) {
        Long tenantId = TenantContextHolder.requireTenantId();
        access.requirePermission(actorId, tenantId, "role.read");
        List<RoleResponse> roles = jdbc.query("""
                SELECT id, code, name, is_system FROM iam_roles
                WHERE tenant_id IS NULL OR tenant_id=?
                ORDER BY is_system DESC, name
                """, (rs, row) -> new RoleResponse(
                rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                rs.getBoolean("is_system"), List.of()), tenantId);
        List<RoleResponse> withPermissions = new ArrayList<>();
        for (RoleResponse role : roles) {
            List<String> permissions = jdbc.query("""
                    SELECT p.code FROM iam_role_permissions rp
                    JOIN iam_permissions p ON p.id=rp.permission_id
                    WHERE rp.role_id=?
                    ORDER BY p.code
                    """, (rs, row) -> rs.getString(1), role.id());
            withPermissions.add(new RoleResponse(role.id(), role.code(), role.name(), role.systemRole(), permissions));
        }
        return withPermissions;
    }

    @Transactional
    public RoleResponse updatePermissions(Long actorId, Long roleId, UpdateRolePermissionsRequest request) {
        Long tenantId = TenantContextHolder.requireTenantId();
        access.requirePermission(actorId, tenantId, "role.assign");
        Integer exists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM iam_roles WHERE id=? AND (tenant_id IS NULL OR tenant_id=?)",
                Integer.class, roleId, tenantId);
        if (exists == null || exists == 0) throw new ApiException(404, "ROLE_NOT_FOUND");
        Boolean systemRole = jdbc.queryForObject("SELECT is_system FROM iam_roles WHERE id=?", Boolean.class, roleId);
        if (Boolean.TRUE.equals(systemRole) && !access.isPlatformAdmin(actorId)) {
            throw new ApiException(403, "SYSTEM_ROLE_LOCKED");
        }
        jdbc.update("DELETE FROM iam_role_permissions WHERE role_id=?", roleId);
        if (request.permissionCodes() != null) {
            for (String code : new java.util.LinkedHashSet<>(request.permissionCodes())) {
                Long permissionId = jdbc.query("SELECT id FROM iam_permissions WHERE code=?",
                        rs -> rs.next() ? rs.getLong(1) : null, code);
                if (permissionId == null) throw new ApiException(400, "UNKNOWN_PERMISSION");
                jdbc.update("INSERT INTO iam_role_permissions(role_id, permission_id) VALUES(?,?)", roleId, permissionId);
            }
        }
        audit.record(tenantId, actorId, "ROLE_PERMISSIONS_UPDATED", "role", String.valueOf(roleId), null);
        return list(actorId).stream().filter(role -> role.id().equals(roleId)).findFirst()
                .orElseThrow(() -> new ApiException(404, "ROLE_NOT_FOUND"));
    }
}
