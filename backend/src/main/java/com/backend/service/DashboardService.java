package com.backend.service;

import com.backend.dto.ErpCoreDtos.DashboardOverviewResponse;
import com.backend.security.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DashboardService {
    private final JdbcTemplate jdbc;
    private final TenantAccessService access;

    public DashboardOverviewResponse overview(Long actorId) {
        Long tenantId = TenantContextHolder.requireTenantId();
        access.requirePermission(actorId, tenantId, "dashboard.read");
        var tenant = jdbc.query("SELECT name, type FROM ten_tenants WHERE id=?",
                rs -> rs.next() ? new String[]{rs.getString(1), rs.getString(2)} : null, tenantId);
        if (tenant == null) tenant = new String[]{"", ""};
        Long members = jdbc.queryForObject("""
                SELECT COUNT(*) FROM iam_memberships
                WHERE tenant_id=? AND status='ACTIVE' AND (expires_at IS NULL OR expires_at>=CURRENT_DATE)
                """, Long.class, tenantId);
        Long invitations = jdbc.queryForObject(
                "SELECT COUNT(*) FROM iam_invitations WHERE tenant_id=? AND status='PENDING' AND expires_at>CURRENT_TIMESTAMP", Long.class, tenantId);
        Long modules = jdbc.queryForObject(
                "SELECT COUNT(*) FROM mod_tenant_modules WHERE tenant_id=? AND status='ENABLED'", Long.class, tenantId);
        return new DashboardOverviewResponse(
                tenantId, tenant[0], tenant[1],
                members == null ? 0 : members,
                invitations == null ? 0 : invitations,
                modules == null ? 0 : modules,
                access.permissions(actorId, tenantId));
    }
}
