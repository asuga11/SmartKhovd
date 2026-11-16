package com.backend.service;

import com.backend.dto.ErpCoreDtos.AuditLogResponse;
import com.backend.security.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AuditLogService {
    private final JdbcTemplate jdbc;
    private final TenantAccessService access;

    public void record(Long tenantId, Long actorUserId, String action, String resourceType, String resourceId, String details) {
        String safeDetails = details == null ? null : details.substring(0, Math.min(details.length(), 500));
        jdbc.update("""
                INSERT INTO sys_audit_logs(tenant_id, actor_user_id, action, resource_type, resource_id, details)
                VALUES(?,?,?,?,?,?)
                """, tenantId, actorUserId, action, resourceType, resourceId, safeDetails);
    }

    public List<AuditLogResponse> list(Long actorId, int page, int size) {
        Long tenantId = TenantContextHolder.requireTenantId();
        access.requirePermission(actorId, tenantId, "audit.read");
        int limit = Math.min(Math.max(size, 1), 100);
        int offset = Math.max(page, 0) * limit;
        return jdbc.query("""
                SELECT id, tenant_id, actor_user_id, action, resource_type, resource_id, details, created_at
                FROM sys_audit_logs
                WHERE tenant_id=?
                ORDER BY id DESC
                LIMIT ? OFFSET ?
                """, (rs, row) -> new AuditLogResponse(
                rs.getLong("id"),
                (Long) rs.getObject("tenant_id"),
                (Long) rs.getObject("actor_user_id"),
                rs.getString("action"),
                rs.getString("resource_type"),
                rs.getString("resource_id"),
                rs.getString("details"),
                rs.getTimestamp("created_at").toLocalDateTime()
        ), tenantId, limit, offset);
    }
}
