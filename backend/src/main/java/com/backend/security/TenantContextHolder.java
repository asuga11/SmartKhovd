package com.backend.security;

import com.backend.exception.ApiException;

public final class TenantContextHolder {
    private static final ThreadLocal<Long> TENANT_ID = new ThreadLocal<>();

    private TenantContextHolder() {}

    public static Long getTenantId() { return TENANT_ID.get(); }
    public static Long requireTenantId() {
        Long tenantId = TENANT_ID.get();
        if (tenantId == null) throw new ApiException(403, "ACTIVE_WORKSPACE_MEMBERSHIP_REQUIRED");
        return tenantId;
    }
    static void setTenantId(Long tenantId) { TENANT_ID.set(tenantId); }
    static void clear() { TENANT_ID.remove(); }
}
