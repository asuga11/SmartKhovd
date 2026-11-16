package com.backend.service;

import com.backend.dto.ErpCoreDtos.ModuleResponse;
import com.backend.security.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.LinkedHashSet;
import com.backend.exception.ApiException;

@Service
@RequiredArgsConstructor
public class ModuleCatalogService {
    public static final List<String> FEATURES = List.of("JOBS", "REQUESTS", "DEPARTMENTS", "MEMBERS", "REPORTS", "MEETINGS");
    private final JdbcTemplate jdbc;
    private final TenantAccessService access;

    public List<ModuleResponse> platformCatalog(Long actorId) {
        requirePlatformAdmin(actorId);
        return jdbc.query("SELECT id,code,name,is_core FROM mod_modules WHERE code IN ('CORE','JOBS','REQUESTS','DEPARTMENTS','MEMBERS','REPORTS','MEETINGS') ORDER BY is_core DESC,id",
                (rs, row) -> new ModuleResponse(rs.getLong("id"), rs.getString("code"),
                        rs.getString("name"), rs.getBoolean("is_core"), "AVAILABLE"));
    }

    public List<ModuleResponse> platformWorkspaceModules(Long actorId, Long tenantId) {
        requirePlatformAdmin(actorId);
        Integer active = jdbc.queryForObject("SELECT COUNT(*) FROM ten_tenants WHERE id=? AND status='ACTIVE'", Integer.class, tenantId);
        if (active == null || active == 0) throw new ApiException(404, "WORKSPACE_NOT_FOUND");
        return workspaceModules(tenantId);
    }

    @Transactional
    public List<ModuleResponse> setMeetingsEnabled(Long actorId, Long tenantId, boolean enabled) {
        requirePlatformAdmin(actorId);
        Long active = jdbc.query("SELECT id FROM ten_tenants WHERE id=? AND status='ACTIVE' FOR UPDATE",
                rs -> rs.next() ? rs.getLong(1) : null, tenantId);
        if (active == null) throw new ApiException(404, "WORKSPACE_NOT_FOUND");
        Long moduleId = jdbc.queryForObject("SELECT id FROM mod_modules WHERE code='MEETINGS'", Long.class);
        String status = enabled ? "ENABLED" : "DISABLED";
        Long assignment = jdbc.query("SELECT module_id FROM mod_tenant_modules WHERE tenant_id=? AND module_id=? FOR UPDATE",
                rs -> rs.next() ? rs.getLong(1) : null, tenantId, moduleId);
        if (assignment != null) {
            jdbc.update("UPDATE mod_tenant_modules SET status=? WHERE tenant_id=? AND module_id=?", status, tenantId, moduleId);
        } else {
            jdbc.update("INSERT INTO mod_tenant_modules(tenant_id,module_id,status) VALUES(?,?,?)", tenantId, moduleId, status);
        }
        return workspaceModules(tenantId);
    }

    private void requirePlatformAdmin(Long actorId) {
        if (!access.isPlatformAdmin(actorId)) throw new ApiException(403, "PLATFORM_ADMIN_REQUIRED");
    }

    public List<String> validateSelection(List<String> requested) {
        if (requested == null) return FEATURES;
        var selected = new LinkedHashSet<String>();
        for (String code : requested) {
            if (code == null || !(FEATURES.contains(code) || "CORE".equals(code))) throw new ApiException(400, "UNKNOWN_MODULE_CODE");
            selected.add(code);
        }
        return List.copyOf(selected);
    }

    public void enableSelectedModules(Long tenantId, List<String> selected) {
        enableCoreModules(tenantId);
        jdbc.update("INSERT INTO ten_settings(tenant_id,setting_key,setting_value) VALUES(?,'features.configured','true')", tenantId);
        for (String code : selected) {
            jdbc.update("""
                    INSERT INTO mod_tenant_modules(tenant_id,module_id,status)
                    SELECT ?,id,'ENABLED' FROM mod_modules WHERE code=?
                    AND id NOT IN (SELECT module_id FROM mod_tenant_modules WHERE tenant_id=?)
                    """, tenantId, code, tenantId);
        }
    }

    public List<String> enabledFeatureCodes(Long tenantId) {
        Integer configured = jdbc.queryForObject("SELECT COUNT(*) FROM ten_settings WHERE tenant_id=? AND setting_key='features.configured'", Integer.class, tenantId);
        var enabled = jdbc.query("""
                SELECT m.code FROM mod_modules m JOIN mod_tenant_modules tm ON tm.module_id=m.id
                WHERE tm.tenant_id=? AND tm.status='ENABLED'
                AND m.code IN ('JOBS','REQUESTS','DEPARTMENTS','MEMBERS','REPORTS','MEETINGS') ORDER BY m.id
                """, (rs, row) -> rs.getString(1), tenantId);
        if (configured != null && configured > 0) return enabled;
        return FEATURES.stream().filter(code -> !"MEETINGS".equals(code) || enabled.contains(code)).toList();
    }

    public List<ModuleResponse> list(Long actorId) {
        Long tenantId = TenantContextHolder.requireTenantId();
        access.requirePermission(actorId, tenantId, "module.read");
        return workspaceModules(tenantId);
    }

    private List<ModuleResponse> workspaceModules(Long tenantId) {
        return jdbc.query("""
                SELECT m.id, m.code, m.name, m.is_core, COALESCE(tm.status, 'DISABLED') AS status
                FROM mod_modules m
                LEFT JOIN mod_tenant_modules tm ON tm.module_id=m.id AND tm.tenant_id=?
                WHERE m.code IN ('CORE','JOBS','REQUESTS','DEPARTMENTS','MEMBERS','REPORTS','MEETINGS')
                ORDER BY m.is_core DESC, m.name
                """, (rs, row) -> new ModuleResponse(
                rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                rs.getBoolean("is_core"), rs.getString("status")), tenantId);
    }

    public void enableCoreModules(Long tenantId) {
        jdbc.update("""
                INSERT INTO mod_tenant_modules(tenant_id, module_id, status)
                SELECT ?, id, 'ENABLED' FROM mod_modules WHERE is_core=TRUE
                AND id NOT IN (SELECT module_id FROM mod_tenant_modules WHERE tenant_id=?)
                """, tenantId, tenantId);
        jdbc.update("""
                INSERT INTO ten_settings(tenant_id, setting_key, setting_value)
                SELECT ?, 'locale', 'mn-MN' FROM (SELECT 1) x
                WHERE NOT EXISTS (SELECT 1 FROM ten_settings WHERE tenant_id=? AND setting_key='locale')
                """, tenantId, tenantId);
    }
}
