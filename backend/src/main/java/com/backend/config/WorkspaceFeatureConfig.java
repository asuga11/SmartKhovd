package com.backend.config;

import com.backend.exception.ApiException;
import com.backend.security.AuthUtils;
import com.backend.security.TenantContextHolder;
import com.backend.service.ModuleCatalogService;
import com.backend.service.TenantAccessService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.regex.Pattern;

@Configuration
@RequiredArgsConstructor
public class WorkspaceFeatureConfig implements WebMvcConfigurer {
    private final ModuleCatalogService modules;
    private final TenantAccessService access;
    private final JdbcTemplate jdbc;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                String path = request.getRequestURI().substring(request.getContextPath().length())
                        .replaceFirst("^/api(?:/v1)?/", "/");
                Long tenantId = TenantContextHolder.getTenantId();
                String feature = null;
                var workspace = Pattern.compile("^/workspaces/(\\d+)/(members|departments|overview)(?:/.*)?$").matcher(path);
                if (workspace.matches()) {
                    if (path.endsWith("/members/me/employment")) return true;
                    tenantId = Long.parseLong(workspace.group(1));
                    feature = switch (workspace.group(2)) {
                        case "members" -> "MEMBERS";
                        case "departments" -> "DEPARTMENTS";
                        default -> "REPORTS";
                    };
                } else if (path.matches("^/(jobs|departments)(/.*)?$") || path.startsWith("/logs/job/")) feature = "JOBS";
                else if (path.matches("^/requests(/.*)?$")) feature = "REQUESTS";
                else if (path.matches("^/(reports|dashboard|audit-logs)(/.*)?$") || path.startsWith("/logs/user/")) feature = "REPORTS";
                else if (path.matches("^/(members|invitations|roles)(/.*)?$")) feature = "MEMBERS";
                else if (tenantId != null && path.matches("^/files/\\d+/download$")) {
                    Long fileId = Long.valueOf(path.split("/")[2]);
                    feature = jdbc.query("SELECT job_id,request_id FROM job_files WHERE id=? AND tenant_id=?",
                            rs -> rs.next() ? (rs.getObject("request_id") != null ? "REQUESTS" : "JOBS") : null, fileId, tenantId);
                }
                if (feature == null || tenantId == null) return true;
                // Platform administration can still inspect registrations and provision accounts.
                if (access.isPlatformAdmin(AuthUtils.currentUserId())) return true;
                if (!modules.enabledFeatureCodes(tenantId).contains(feature)) {
                    throw new ApiException(403, "WORKSPACE_FEATURE_DISABLED: " + feature);
                }
                return true;
            }
        }).addPathPatterns("/api/**");
    }
}
