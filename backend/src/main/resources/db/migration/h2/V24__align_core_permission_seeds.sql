-- Keep the test database's system roles and grants aligned with MySQL V20.
INSERT INTO iam_roles(tenant_id,name,code,is_system) VALUES
(NULL,'Platform Support','PLATFORM_SUPPORT',TRUE),
(NULL,'Organization Admin','ORG_ADMIN',TRUE),
(NULL,'Club Admin','CLUB_ADMIN',TRUE),
(NULL,'HR Manager','HR_MANAGER',TRUE),
(NULL,'Finance Manager','FINANCE_MANAGER',TRUE);

INSERT INTO iam_permissions(code,module_code,description) VALUES
('module.manage','CORE','Enable or disable modules'),
('organization.create','CORE','Create organization workspace'),
('club.create','CORE','Create club workspace'),
('settings.read','CORE','Read tenant settings'),
('settings.write','CORE','Update tenant settings');

INSERT INTO iam_role_permissions(role_id,permission_id)
SELECT r.id,p.id FROM iam_roles r CROSS JOIN iam_permissions p
WHERE r.tenant_id IS NULL AND r.code IN ('SUPER_ADMIN','ORG_OWNER','ORG_ADMIN','CLUB_OWNER','CLUB_ADMIN');

INSERT INTO iam_role_permissions(role_id,permission_id)
SELECT r.id,p.id FROM iam_roles r CROSS JOIN iam_permissions p
WHERE r.tenant_id IS NULL AND r.code IN ('MEMBER','HR_MANAGER','FINANCE_MANAGER','PLATFORM_SUPPORT')
AND p.code IN ('dashboard.read','membership.read','module.read');

INSERT INTO mod_modules(code,name,is_core) VALUES
('EVENTS','Events',FALSE),('DOCUMENTS','Documents',FALSE),('INVENTORY','Inventory',FALSE);
