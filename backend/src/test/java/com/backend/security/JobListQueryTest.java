package com.backend.security;

import com.backend.service.JobService;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class JobListQueryTest {
    @Autowired JobService jobs;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManagerFactory emf;

    @Test void manyDistinctAssigneesAndCategoriesDoNotCausePerRowSelects() {
        String key = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO ten_tenants(public_id,name,slug,type,logo_url) VALUES(?,?,?,'ORGANIZATION','test.png')", key, key, key);
        Long tenant = jdbc.queryForObject("SELECT id FROM ten_tenants WHERE public_id=?", Long.class, key);
        for (int i = 0; i < 30; i++) {
            String name = key + i;
            jdbc.update("INSERT INTO users(username,password_hash,full_name,role,is_active,failed_attempts) VALUES(?,'unused',?,'WORKER',TRUE,0)", name, "Employee " + i);
            Long user = jdbc.queryForObject("SELECT id FROM users WHERE username=?", Long.class, name);
            jdbc.update("INSERT INTO departments(tenant_id,code,name,is_active) VALUES(?,?,?,TRUE)", tenant, "C" + i, "Category " + i);
            Long department = jdbc.queryForObject("SELECT id FROM departments WHERE tenant_id=? AND code=?", Long.class, tenant, "C" + i);
            jdbc.update("INSERT INTO jobs(tenant_id,job_code,title,created_by,assigned_to,department_id,status,is_confirmed,created_at) VALUES(?,?,?,?,?,?,'NEW',FALSE,CURRENT_TIMESTAMP)", tenant, name, "Work " + i, user, user, department);
        }
        var statistics = emf.unwrap(SessionFactory.class).getStatistics();
        boolean previous = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        TenantContextHolder.setTenantId(tenant);
        try {
            var result = jobs.all();
            assertEquals(30, result.size());
            assertTrue(result.stream().allMatch(job -> job.getAssignedToName().startsWith("Employee ") && job.getDepartmentName().startsWith("Category ")));
            assertTrue(statistics.getPrepareStatementCount() > 0);
            assertTrue(statistics.getPrepareStatementCount() <= 3, "Expected bounded list/user queries, got " + statistics.getPrepareStatementCount());
        } finally {
            TenantContextHolder.clear();
            statistics.setStatisticsEnabled(previous);
        }
    }
}
