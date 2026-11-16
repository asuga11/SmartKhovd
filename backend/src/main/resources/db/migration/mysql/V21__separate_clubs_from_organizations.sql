UPDATE ten_tenants
SET parent_tenant_id = NULL
WHERE type = 'CLUB' AND parent_tenant_id IS NOT NULL;
