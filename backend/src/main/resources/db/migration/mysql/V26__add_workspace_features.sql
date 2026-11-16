INSERT IGNORE INTO mod_modules(code,name,is_core) VALUES
('JOBS','Ажил',0),('REQUESTS','Хүсэлт',0),('DEPARTMENTS','Хэлтэс',0),('MEMBERS','Гишүүд',0),('REPORTS','Тайлан',0);

-- Preserve all existing ERP capabilities when introducing feature selection.
INSERT IGNORE INTO mod_tenant_modules(tenant_id,module_id,status)
SELECT t.id,m.id,'ENABLED' FROM ten_tenants t JOIN mod_modules m
ON m.code IN ('JOBS','REQUESTS','DEPARTMENTS','MEMBERS','REPORTS');
INSERT IGNORE INTO ten_settings(tenant_id,setting_key,setting_value)
SELECT id,'features.configured','true' FROM ten_tenants;
