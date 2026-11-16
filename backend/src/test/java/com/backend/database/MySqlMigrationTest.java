package com.backend.database;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.sql.Connection;
import java.sql.DriverManager;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Runs only against an explicitly supplied disposable MySQL instance, never the app DB_URL. */
@EnabledIfEnvironmentVariable(named = "MYSQL_TEST_URL", matches = ".+")
class MySqlMigrationTest {
    private Connection admin;
    private String schema;
    private String url;
    private final String username = System.getenv().getOrDefault("MYSQL_TEST_USERNAME", "root");
    private final String password = System.getenv().getOrDefault("MYSQL_TEST_PASSWORD", "");

    @BeforeEach void createIsolatedSchema() throws Exception {
        String base = System.getenv("MYSQL_TEST_URL");
        // Accept an instance URL without a schema; only generated erp_test_* schemas are modified.
        if (!base.matches("jdbc:mysql://[^/]+/?(?:\\?.*)?")) {
            throw new IllegalArgumentException("MYSQL_TEST_URL must be a MySQL instance URL without a database name");
        }
        admin = DriverManager.getConnection(base, username, password);
        schema = "erp_test_" + UUID.randomUUID().toString().replace("-", "");
        admin.createStatement().execute("CREATE DATABASE `" + schema + "` CHARACTER SET utf8mb4");
        int query = base.indexOf('?');
        String host = query < 0 ? base : base.substring(0, query);
        url = host.replaceAll("/$", "") + "/" + schema + (query < 0 ? "" : base.substring(query));
    }

    @AfterEach void dropIsolatedSchema() throws Exception {
        if (admin != null) {
            try {
                if (schema != null) admin.createStatement().execute("DROP DATABASE `" + schema + "`");
            } finally { admin.close(); }
        }
    }

    private Flyway flyway(String target) {
        var config = Flyway.configure().dataSource(url, username, password)
                .locations("classpath:db/migration/mysql").baselineOnMigrate(true).baselineVersion("14");
        if (target != null) config.target(target);
        return config.load();
    }

    private long number(Connection c, String sql) throws Exception {
        try (var statement = c.createStatement(); var result = statement.executeQuery(sql)) {
            assertTrue(result.next());
            return result.getLong(1);
        }
    }

    @Test void freshDatabaseMigratesAndRestartHasNoPendingChanges() throws Exception {
        assertTrue(flyway(null).migrate().migrationsExecuted > 0);
        flyway(null).validate();
        assertEquals(0, flyway(null).migrate().migrationsExecuted);
        var factory = new org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean();
        factory.setDataSource(new org.springframework.jdbc.datasource.DriverManagerDataSource(url, username, password));
        factory.setPackagesToScan("com.backend.entity");
        factory.setJpaVendorAdapter(new org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter());
        factory.setJpaPropertyMap(java.util.Map.of("hibernate.hbm2ddl.auto", "validate"));
        try {
            factory.afterPropertiesSet();
            assertNotNull(factory.getObject());
        } finally { factory.destroy(); }
        try (var c = DriverManager.getConnection(url, username, password)) {
            assertEquals(1, number(c, "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='users' AND column_name='deleted_at'"));
            assertEquals(6, number(c, "SELECT COUNT(*) FROM mod_modules WHERE code IN ('JOBS','REQUESTS','DEPARTMENTS','MEMBERS','REPORTS','MEETINGS')"));
            assertEquals(4, number(c, "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name IN ('meetings','meeting_attendance','meeting_minutes_entries','meeting_minutes_replies')"));
            assertEquals(1, number(c, "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='meetings' AND column_name='minutes_recorder_id'"));
            assertEquals(0, number(c, "SELECT COUNT(*) FROM flyway_schema_history WHERE success=0"));
            assertEquals(1, number(c, "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='app_notifications'"));
            assertEquals(1, number(c, "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='app_notification_preferences'"));
            assertEquals(2, number(c, "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name IN ('app_push_devices','app_push_deliveries')"));
        }
    }

    @Test void legacyBaselineUpgradePreservesAndScopesExistingWork() throws Exception {
        // A real pre-Flyway schema, followed by the existing baseline=14 policy.
        try (var c = DriverManager.getConnection(url, username, password)) {
            ScriptUtils.executeSqlScript(c, new ClassPathResource("db/migration/mysql/V14__create_legacy_application_core.sql"));
        }
        flyway("18").migrate();
        try (var c = DriverManager.getConnection(url, username, password); var s = c.createStatement()) {
            s.executeUpdate("INSERT INTO users(id,username,password_hash,role) VALUES(1,'legacy-user','unused','WORKER')");
            s.executeUpdate("INSERT INTO ten_tenants(id,public_id,name,slug,type,logo_url) VALUES(1,UUID(),'Legacy org','legacy','ORGANIZATION','logo.png')");
            s.executeUpdate("INSERT INTO iam_memberships(user_id,tenant_id,role) VALUES(1,1,'ORG_MEMBER')");
            s.executeUpdate("INSERT INTO departments(id,code,name) VALUES(1,'OPS','Operations')");
            s.executeUpdate("UPDATE users SET department_id=1 WHERE id=1");
            s.executeUpdate("INSERT INTO requests(id,request_code,title,requested_by,status) VALUES(1,'R-1','Retained request',1,'NEW')");
            s.executeUpdate("INSERT INTO jobs(id,job_code,title,created_by,assigned_to,request_id,status) VALUES(1,'J-1','Retained job',1,1,1,'NEW')");
        }
        flyway(null).migrate();
        flyway(null).validate();
        try (var c = DriverManager.getConnection(url, username, password)) {
            assertEquals(1, number(c, "SELECT COUNT(*) FROM jobs WHERE id=1 AND tenant_id=1 AND title='Retained job'"));
            assertEquals(0, number(c, "SELECT is_public FROM jobs WHERE id=1"));
            assertEquals(1, number(c, "SELECT COUNT(*) FROM requests WHERE id=1 AND tenant_id=1"));
            assertEquals(1, number(c, "SELECT COUNT(*) FROM departments WHERE id=1 AND tenant_id=1"));
            assertEquals(1, number(c, "SELECT COUNT(*) FROM iam_memberships WHERE user_id=1 AND tenant_id=1 AND work_role='WORKER'"));
            assertThrows(java.sql.SQLException.class, () -> c.createStatement().executeUpdate("UPDATE iam_memberships SET work_role='ADMIN' WHERE user_id=1"));
            assertEquals(6, number(c, "SELECT COUNT(*) FROM mod_tenant_modules tm JOIN mod_modules m ON m.id=tm.module_id WHERE tm.tenant_id=1 AND tm.status='ENABLED' AND m.code IN ('JOBS','REQUESTS','DEPARTMENTS','MEMBERS','REPORTS','MEETINGS')"));
            assertEquals(1, number(c, "SELECT COUNT(*) FROM flyway_schema_history WHERE type='BASELINE' AND version='14'"));
            assertThrows(java.sql.SQLException.class, () -> c.createStatement().executeUpdate(
                    "INSERT INTO jobs(job_code,title,created_by,status,tenant_id) VALUES('invalid','Invalid tenant',1,'NEW',99999)"));
        }
    }
}
