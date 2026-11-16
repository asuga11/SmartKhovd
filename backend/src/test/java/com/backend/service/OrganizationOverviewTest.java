package com.backend.service;

import com.backend.entity.User;
import com.backend.enums.Role;
import com.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class OrganizationOverviewTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired WebApplicationContext context;

    private Long workspace(String type) {
        String key = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO ten_tenants(public_id,name,slug,type,logo_url) VALUES(?,?,?,?,?)", key, "Overview organization", key, type, "test.png");
        return jdbc.queryForObject("SELECT id FROM ten_tenants WHERE public_id=?", Long.class, key);
    }
    private Long department(Long workspace, String name) {
        jdbc.update("INSERT INTO org_departments(tenant_id,code,name) VALUES(?,?,?)", workspace, name, name);
        return jdbc.queryForObject("SELECT id FROM org_departments WHERE tenant_id=? AND name=?", Long.class, workspace, name);
    }
    private User member(Long workspace, Role role, String membershipRole, Long department) {
        User user = users.save(User.builder().username(UUID.randomUUID().toString()).fullName("Overview employee").passwordHash("unused").role(role).build());
        jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status,department_id) VALUES(?,?,?,'ACTIVE',?)", user.getId(), workspace, membershipRole, department);
        jdbc.update("UPDATE iam_memberships SET work_role=? WHERE user_id=? AND tenant_id=?", role.name(), user.getId(), workspace);
        return user;
    }
    private void job(Long workspace, User creator, User assignee, String title) {
        jdbc.update("INSERT INTO jobs(tenant_id,job_code,title,status,is_confirmed,created_by,assigned_to,created_at) VALUES(?,?,?,'NEW',FALSE,?,?,CURRENT_TIMESTAMP)",
                workspace, UUID.randomUUID().toString(), title, creator.getId(), assignee == null ? null : assignee.getId());
    }
    private void request(Long workspace, User creator, String title) {
        jdbc.update("INSERT INTO requests(tenant_id,request_code,title,status,requested_by,created_at) VALUES(?,?,?,'NEW',?,CURRENT_TIMESTAMP)",
                workspace, UUID.randomUUID().toString(), title, creator.getId());
    }
    private RequestPostProcessor auth(User user) {
        return authentication(new UsernamePasswordAuthenticationToken(user.getId(), null, List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole()))));
    }
    private MockMvc mvc() { return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build(); }
    private String path(Long workspace) { return "/api/v1/workspaces/" + workspace + "/overview"; }

    @Test
    void directorSelectsOneDepartmentAllDepartmentsOrUnassignedWithoutForeignData() throws Exception {
        Long workspace = workspace("ORGANIZATION");
        Long finance = department(workspace, "Finance");
        Long hr = department(workspace, "HR");
        User director = member(workspace, Role.DIRECTOR, "ORG_MEMBER", null);
        User accountant = member(workspace, Role.WORKER, "ORG_MEMBER", finance);
        User recruiter = member(workspace, Role.WORKER, "ORG_MEMBER", hr);
        job(workspace, director, accountant, "Finance job");
        job(workspace, director, recruiter, "HR job");
        job(workspace, director, null, "Unassigned job");
        request(workspace, accountant, "Finance request");
        request(workspace, recruiter, "HR request");
        request(workspace, director, "Unassigned request");
        Long otherWorkspace = workspace("ORGANIZATION");
        Long otherDepartment = department(otherWorkspace, "Other");
        User foreign = member(otherWorkspace, Role.WORKER, "ORG_MEMBER", otherDepartment);
        job(otherWorkspace, foreign, foreign, "Foreign job");
        request(otherWorkspace, foreign, "Foreign request");
        var mvc = mvc();
        mvc.perform(get(path(workspace)).with(auth(director))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.departments.length()").value(2))
                .andExpect(jsonPath("$.data.members.length()").value(3))
                .andExpect(jsonPath("$.data.jobs.length()").value(3))
                .andExpect(jsonPath("$.data.requests.length()").value(3));
        mvc.perform(get(path(workspace)).param("departmentId", finance.toString()).with(auth(director))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.members.length()").value(1))
                .andExpect(jsonPath("$.data.jobs.length()").value(1))
                .andExpect(jsonPath("$.data.jobs[0].title").value("Finance job"))
                .andExpect(jsonPath("$.data.requests[0].title").value("Finance request"));
        mvc.perform(get(path(workspace)).param("departmentId", "0").with(auth(director))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.members.length()").value(1))
                .andExpect(jsonPath("$.data.jobs.length()").value(1))
                .andExpect(jsonPath("$.data.jobs[0].title").value("Unassigned job"))
                .andExpect(jsonPath("$.data.requests[0].title").value("Unassigned request"));
        mvc.perform(get(path(workspace)).param("departmentId", otherDepartment.toString()).with(auth(director))).andExpect(status().isNotFound());
        mvc.perform(get(path(otherWorkspace)).with(auth(director))).andExpect(status().isForbidden());
    }

    @Test
    void membershipDirectorOverseesOtherDepartmentsRegardlessOfAccountRole() throws Exception {
        Long workspace = workspace("ORGANIZATION");
        Long finance = department(workspace, "Finance");
        Long teaching = department(workspace, "Teaching");
        User director = member(workspace, Role.WORKER, "ORG_MEMBER", finance);
        jdbc.update("UPDATE iam_memberships SET work_role='DIRECTOR' WHERE user_id=? AND tenant_id=?", director.getId(), workspace);
        User teacher = member(workspace, Role.WORKER, "ORG_MEMBER", teaching);
        job(workspace, director, director, "Finance work");
        job(workspace, teacher, teacher, "Teaching work");
        var mvc = mvc();
        mvc.perform(get(path(workspace)).with(auth(director))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.jobs.length()").value(2));
        mvc.perform(get(path(workspace)).param("departmentId", teaching.toString()).with(auth(director)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.jobs.length()").value(1))
                .andExpect(jsonPath("$.data.jobs[0].title").value("Teaching work"));
        mvc.perform(get(path(workspace)).with(auth(teacher))).andExpect(status().isForbidden());
        jdbc.update("UPDATE iam_memberships SET work_role='WORKER' WHERE user_id=? AND tenant_id=?", director.getId(), workspace);
        mvc.perform(get(path(workspace)).with(auth(director))).andExpect(status().isForbidden());
    }

    @Test
    void onlyOrganizationManagersCanAccessOverviewAndExpiredMembershipIsRejected() throws Exception {
        Long workspace = workspace("ORGANIZATION");
        User owner = member(workspace, Role.MEMBER, "ORG_OWNER", null);
        User orgAdmin = member(workspace, Role.WORKER, "ORG_ADMIN", null);
        User worker = member(workspace, Role.WORKER, "ORG_MEMBER", null);
        User director = member(workspace, Role.DIRECTOR, "ORG_MEMBER", null);
        var mvc = mvc();
        for (User manager : List.of(owner, orgAdmin, director)) {
            mvc.perform(get(path(workspace)).with(auth(manager))).andExpect(status().isOk());
        }
        mvc.perform(get(path(workspace)).with(auth(worker))).andExpect(status().isForbidden());
        mvc.perform(get(path(workspace)).param("departmentId", "-1").with(auth(owner))).andExpect(status().isNotFound());
        jdbc.update("UPDATE iam_memberships SET expires_at=DATE '2020-01-01' WHERE user_id=? AND tenant_id=?", director.getId(), workspace);
        mvc.perform(get(path(workspace)).with(auth(director))).andExpect(status().isForbidden());
        Long club = workspace("CLUB");
        User president = member(club, Role.MEMBER, "CLUB_OWNER", null);
        mvc.perform(get(path(club)).with(auth(president))).andExpect(status().isBadRequest());
    }
}
