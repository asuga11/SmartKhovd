package com.backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@RequiredArgsConstructor
public class TenantMembershipFilter extends OncePerRequestFilter {
    private final JdbcTemplate jdbc;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        String requestPath = request.getRequestURI().substring(request.getContextPath().length());
        return path.startsWith("/api/v1/auth") || path.startsWith("/api/auth")
                || requestPath.matches("^/api(?:/v1)?/notifications/devices(?:/[^/]+)?$")
                || path.equals("/api/v1/workspaces") || path.startsWith("/api/v1/workspaces/")
                || path.equals("/api/workspaces") || path.startsWith("/api/workspaces/")
                || path.equals("/api/v1/organizations") || path.equals("/api/v1/clubs")
                || path.startsWith("/api/v1/tenants/")
                || path.equals("/api/v1/invitations/accept");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestedTenant = request.getHeader("X-Workspace-ID");
        if (requestedTenant == null || requestedTenant.isBlank()) {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            Long inferredTenantId = inferSoleTenant(authentication);
            if (inferredTenantId != null) {
                inWorkspace(request, response, chain, authentication, inferredTenantId);
                return;
            }
            chain.doFilter(request, response);
            return;
        }

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        Long userId = authentication != null && authentication.getPrincipal() instanceof Long id ? id : null;
        long tenantId;
        try {
            tenantId = Long.parseLong(requestedTenant);
        } catch (NumberFormatException e) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "INVALID_WORKSPACE_ID");
            return;
        }
        if (tenantId < 1) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "INVALID_WORKSPACE_ID");
            return;
        }
        if (userId == null) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "UNAUTHORIZED");
            return;
        }

        boolean platformAdmin = authentication != null
                && authentication.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"));
        if (platformAdmin) {
            Integer activeTenant = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM ten_tenants WHERE id=? AND status='ACTIVE'",
                    Integer.class, tenantId);
            if (activeTenant == null || activeTenant == 0) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND, "WORKSPACE_NOT_FOUND");
                return;
            }
            TenantContextHolder.setTenantId(tenantId);
            try {
                chain.doFilter(request, response);
            } finally {
                TenantContextHolder.clear();
            }
            return;
        }

        inWorkspace(request, response, chain, authentication, tenantId);
    }

    private void inWorkspace(HttpServletRequest request, HttpServletResponse response, FilterChain chain,
                             Authentication original, Long tenantId) throws IOException, ServletException {
        boolean admin = original.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"));
        String workRole = admin ? "ADMIN" : jdbc.query("""
                SELECT m.work_role FROM iam_memberships m JOIN ten_tenants t ON t.id=m.tenant_id
                JOIN users u ON u.id=m.user_id AND u.is_active=TRUE AND u.role<>'ADMIN'
                WHERE m.user_id=? AND m.tenant_id=? AND m.status='ACTIVE'
                AND (m.expires_at IS NULL OR m.expires_at>=CURRENT_DATE) AND t.status='ACTIVE'
                """, rs -> rs.next() ? rs.getString(1) : null, original.getPrincipal(), tenantId);
        if (workRole == null || !java.util.Set.of("ADMIN", "DIRECTOR", "WORKER", "SUPPORTER", "MODERATOR", "MEMBER").contains(workRole)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "ACTIVE_WORKSPACE_MEMBERSHIP_REQUIRED");
            return;
        }
        var scoped = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                original.getPrincipal(), original.getCredentials(), List.of(new SimpleGrantedAuthority("ROLE_" + workRole)));
        scoped.setDetails(original.getDetails());
        SecurityContextHolder.getContext().setAuthentication(scoped);
        TenantContextHolder.setTenantId(tenantId);
        try {
            chain.doFilter(request, response);
        } finally {
            TenantContextHolder.clear();
            SecurityContextHolder.getContext().setAuthentication(original);
        }
    }

    private Long inferSoleTenant(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof Long userId)) return null;
        boolean platformAdmin = authentication.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"));
        if (platformAdmin) {
            List<Long> tenantIds = jdbc.query(
                    "SELECT id FROM ten_tenants WHERE status='ACTIVE' ORDER BY id LIMIT 2",
                    (rs, rowNum) -> rs.getLong("id"));
            return tenantIds.size() == 1 ? tenantIds.get(0) : null;
        }
        List<Long> tenantIds = jdbc.query("""
                SELECT m.tenant_id
                FROM iam_memberships m JOIN ten_tenants t ON t.id=m.tenant_id
                WHERE m.user_id=? AND m.status='ACTIVE'
                  AND (m.expires_at IS NULL OR m.expires_at>=CURRENT_DATE) AND t.status='ACTIVE'
                ORDER BY m.tenant_id LIMIT 2
                """, (rs, rowNum) -> rs.getLong("tenant_id"), userId);
        return tenantIds.size() == 1 ? tenantIds.get(0) : null;
    }
}
