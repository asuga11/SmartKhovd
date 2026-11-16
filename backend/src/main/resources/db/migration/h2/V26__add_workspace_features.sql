INSERT INTO mod_modules(code,name,is_core) VALUES
('JOBS','Ажил',FALSE),('REQUESTS','Хүсэлт',FALSE),('DEPARTMENTS','Хэлтэс',FALSE),('MEMBERS','Гишүүд',FALSE),('REPORTS','Тайлан',FALSE);
INSERT INTO mod_tenant_modules(tenant_id,module_id,status)
SELECT t.id,m.id,'ENABLED' FROM ten_tenants t CROSS JOIN mod_modules m
WHERE m.code IN ('JOBS','REQUESTS','DEPARTMENTS','MEMBERS','REPORTS');
INSERT INTO ten_settings(tenant_id,setting_key,setting_value)
SELECT id,'features.configured','true' FROM ten_tenants;
