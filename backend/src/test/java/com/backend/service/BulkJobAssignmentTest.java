package com.backend.service;

import com.backend.entity.User;
import com.backend.enums.Role;
import com.backend.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class BulkJobAssignmentTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired ObjectMapper json;
    @Autowired WebApplicationContext context;
    MockMvc mvc;
    Long tenant, finance;
    User director, first, second, extra;

    @BeforeEach void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        tenant = tenant();
        finance = department(tenant, "Finance");
        director = member(tenant, Role.DIRECTOR, null);
        first = member(tenant, Role.WORKER, finance);
        second = member(tenant, Role.WORKER, finance);
        extra = member(tenant, Role.WORKER, null);
    }
    Long tenant() {
        String key = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO ten_tenants(public_id,name,slug,type,logo_url) VALUES(?,?,?,'ORGANIZATION','test.png')", key, key, key);
        return jdbc.queryForObject("SELECT id FROM ten_tenants WHERE public_id=?", Long.class, key);
    }
    Long department(Long workspace, String name) {
        jdbc.update("INSERT INTO org_departments(tenant_id,code,name) VALUES(?,?,?)", workspace, name, name);
        return jdbc.queryForObject("SELECT id FROM org_departments WHERE tenant_id=? AND code=?", Long.class, workspace, name);
    }
    User member(Long workspace, Role role, Long department) {
        User user = users.saveAndFlush(User.builder().username(UUID.randomUUID().toString()).fullName("Member " + UUID.randomUUID()).passwordHash("unused").role(role).build());
        jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status,work_role,department_id) VALUES(?,?,'ORG_MEMBER','ACTIVE',?,?)", user.getId(), workspace, role == Role.ADMIN ? "MEMBER" : role.name(), department);
        return user;
    }
    RequestPostProcessor auth(User user) {
        return authentication(new UsernamePasswordAuthenticationToken(user.getId(), null, List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole()))));
    }
    String body(List<Long> people, List<Long> departments) throws Exception {
        return json.writeValueAsString(Map.of("job", Map.of("title", "Team work", "description", "Shared instructions", "dueDate", "2026-12-30"), "assignedUserIds", people, "assignedDepartmentIds", departments));
    }
    JsonNode create(List<Long> people, List<Long> departments) throws Exception {
        String result = mvc.perform(post("/api/v1/jobs/bulk").header("X-Workspace-ID", tenant).with(auth(director)).contentType("application/json").content(body(people, departments)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(result).path("data");
    }
    long jobFor(JsonNode jobs, User user) {
        for (JsonNode job : jobs) if (job.path("assignedToId").asLong() == user.getId()) return job.path("id").asLong();
        throw new AssertionError("Missing assigned job");
    }

    @Test void departmentAndDirectSelectionsCreateOneJobPerMemberWithIndependentProgressAndNotifications() throws Exception {
        JsonNode jobs = create(List.of(first.getId(), extra.getId(), first.getId()), List.of(finance, finance));
        assertEquals(3, jobs.size());
        for (JsonNode job : jobs) {
            assertEquals("Team work", job.path("title").asText());
            assertEquals("Shared instructions", job.path("description").asText());
            assertEquals("2026-12-30", job.path("dueDate").asText());
        }
        long firstJob = jobFor(jobs, first), secondJob = jobFor(jobs, second);
        mvc.perform(patch("/api/v1/jobs/" + firstJob + "/accept").header("X-Workspace-ID", tenant).with(auth(first))).andExpect(status().isOk());
        mvc.perform(patch("/api/v1/jobs/" + firstJob + "/status").header("X-Workspace-ID", tenant).with(auth(first))
                .contentType("application/json").content("{\"status\":\"DONE\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/jobs/" + secondJob).header("X-Workspace-ID", tenant).with(auth(second)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("NEW"));
        mvc.perform(patch("/api/v1/jobs/" + firstJob + "/status").header("X-Workspace-ID", tenant).with(auth(second))
                .contentType("application/json").content("{\"status\":\"IN_PROGRESS\"}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/jobs/my").header("X-Workspace-ID", tenant).with(auth(second)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(secondJob));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM app_notifications WHERE tenant_id=? AND kind='JOB_ASSIGNED'", Integer.class, tenant));
        mvc.perform(get("/api/v1/workspaces/" + tenant + "/overview").param("departmentId", finance.toString()).with(auth(director)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.jobs.length()").value(2));
    }

    @Test void departmentAssignmentsExcludeInactiveRemovedExpiredAndPlatformAccounts() throws Exception {
        User inactive = member(tenant, Role.WORKER, finance), removed = member(tenant, Role.WORKER, finance), expired = member(tenant, Role.WORKER, finance);
        member(tenant, Role.ADMIN, finance);
        jdbc.update("UPDATE users SET is_active=FALSE WHERE id=?", inactive.getId());
        jdbc.update("UPDATE iam_memberships SET status='REMOVED' WHERE user_id=? AND tenant_id=?", removed.getId(), tenant);
        jdbc.update("UPDATE iam_memberships SET expires_at=DATE '2020-01-01' WHERE user_id=? AND tenant_id=?", expired.getId(), tenant);
        JsonNode jobs = create(List.of(), List.of(finance));
        assertEquals(2, jobs.size());
        assertNotEquals(jobFor(jobs, first), jobFor(jobs, second));
        // Future joiners do not silently become responsible for work assigned earlier.
        member(tenant, Role.WORKER, finance);
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM jobs WHERE tenant_id=?", Integer.class, tenant));
    }

    @Test void invalidOrForeignSelectionsDoNotCreateAnyJobsOrNotifications() throws Exception {
        Long foreignTenant = tenant(), foreignDepartment = department(foreignTenant, "Foreign");
        User foreignUser = member(foreignTenant, Role.WORKER, foreignDepartment);
        mvc.perform(post("/api/v1/jobs/bulk").header("X-Workspace-ID", tenant).with(auth(director)).contentType("application/json")
                .content(body(List.of(first.getId(), foreignUser.getId()), List.of()))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/jobs/bulk").header("X-Workspace-ID", tenant).with(auth(director)).contentType("application/json")
                .content(body(List.of(first.getId()), List.of(foreignDepartment)))).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/jobs/bulk").header("X-Workspace-ID", tenant).with(auth(director)).contentType("application/json")
                .content(body(List.of(), List.of(department(tenant, "Empty"))))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/jobs/bulk").header("X-Workspace-ID", tenant).with(auth(director)).contentType("application/json")
                .content(body(List.of(), List.of()))).andExpect(status().isBadRequest());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM jobs WHERE tenant_id=?", Integer.class, tenant));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM app_notifications WHERE tenant_id=?", Integer.class, tenant));
    }

    @Test void onlyManagersCanBulkAssignAndDisabledDepartmentsCannotBeUsed() throws Exception {
        mvc.perform(post("/api/v1/jobs/bulk").header("X-Workspace-ID", tenant).with(auth(first)).contentType("application/json")
                .content(body(List.of(second.getId()), List.of()))).andExpect(status().isForbidden());
        jdbc.update("INSERT INTO mod_tenant_modules(tenant_id,module_id,status) SELECT ?,id,'DISABLED' FROM mod_modules WHERE code='DEPARTMENTS'", tenant);
        jdbc.update("INSERT INTO ten_settings(tenant_id,setting_key,setting_value) VALUES(?,'features.configured','true')", tenant);
        jdbc.update("INSERT INTO mod_tenant_modules(tenant_id,module_id,status) SELECT ?,id,'ENABLED' FROM mod_modules WHERE code='JOBS'", tenant);
        mvc.perform(post("/api/v1/jobs/bulk").header("X-Workspace-ID", tenant).with(auth(director)).contentType("application/json")
                .content(body(List.of(), List.of(finance)))).andExpect(status().isForbidden());
        assertEquals(1, create(List.of(first.getId()), List.of()).size());
    }
}
