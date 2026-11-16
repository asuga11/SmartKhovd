package com.backend.service;

import com.backend.entity.User;
import com.backend.enums.Role;
import com.backend.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class PublicJobTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired ObjectMapper json;
    @Autowired WebApplicationContext context;
    MockMvc mvc;
    Long tenant;
    User director, assignee, reader;

    @BeforeEach void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        String key = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO ten_tenants(public_id,name,slug,type,logo_url) VALUES(?,?,?,'ORGANIZATION','test.png')", key, key, key);
        tenant = jdbc.queryForObject("SELECT id FROM ten_tenants WHERE public_id=?", Long.class, key);
        director = member(Role.DIRECTOR);
        assignee = member(Role.WORKER);
        reader = member(Role.MODERATOR);
    }

    User member(Role role) {
        User user = users.saveAndFlush(User.builder().username(UUID.randomUUID().toString()).fullName(role.name()).passwordHash("unused").role(role).build());
        jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status,work_role) VALUES(?,?,'ORG_MEMBER','ACTIVE',?)", user.getId(), tenant, role.name());
        return user;
    }

    RequestPostProcessor auth(User user) {
        return authentication(new UsernamePasswordAuthenticationToken(user.getId(), null, List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole()))));
    }

    Long create(boolean isPublic) throws Exception {
        String result = mvc.perform(post("/api/v1/jobs").header("X-Workspace-ID", tenant).with(auth(director))
                        .contentType("application/json").content(json.writeValueAsString(Map.of("title", "Shared task", "assignedTo", assignee.getId(), "isPublic", isPublic))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.isPublic").value(isPublic))
                .andExpect(jsonPath("$.data.assignedToId").value(assignee.getId())).andReturn().getResponse().getContentAsString();
        return json.readTree(result).path("data").path("id").asLong();
    }

    @Test void publicJobsAppearForOtherMembersAndStillHaveOneResponsibleEmployee() throws Exception {
        Long id = create(true);
        create(false);
        mvc.perform(get("/api/v1/jobs/my").header("X-Workspace-ID", tenant).with(auth(reader)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(id));
        mvc.perform(get("/api/v1/jobs/" + id).header("X-Workspace-ID", tenant).with(auth(reader))).andExpect(status().isOk());
        mvc.perform(patch("/api/v1/jobs/" + id + "/accept").header("X-Workspace-ID", tenant).with(auth(reader))).andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/jobs/" + id + "/status").header("X-Workspace-ID", tenant).with(auth(reader))
                .contentType("application/json").content("{\"status\":\"DONE\"}")).andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/jobs/" + id + "/accept").header("X-Workspace-ID", tenant).with(auth(assignee))).andExpect(status().isOk());
    }

    @Test void assigneeSearchReceivesContactAndMembershipEmploymentFields() throws Exception {
        jdbc.update("INSERT INTO org_departments(tenant_id,code,name) VALUES(?,'TEACH','Teaching')", tenant);
        Long department = jdbc.queryForObject("SELECT id FROM org_departments WHERE tenant_id=? AND code='TEACH'", Long.class, tenant);
        jdbc.update("UPDATE users SET phone='99112233' WHERE id=?", assignee.getId());
        jdbc.update("UPDATE iam_memberships SET department_id=?,position='Teacher' WHERE tenant_id=? AND user_id=?", department, tenant, assignee.getId());
        String result = mvc.perform(get("/api/v1/jobs/assignees").header("X-Workspace-ID", tenant).with(auth(director)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var data = json.readTree(result).path("data");
        var employee = java.util.stream.StreamSupport.stream(data.spliterator(), false)
                .filter(item -> item.path("userId").asLong() == assignee.getId()).findFirst().orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals("99112233", employee.path("phone").asText());
        org.junit.jupiter.api.Assertions.assertEquals("Teaching", employee.path("departmentName").asText());
        org.junit.jupiter.api.Assertions.assertEquals("Teacher", employee.path("position").asText());
    }

    @Test void publicJobRequiresAssigneeAndRejectsInactiveAssignee() throws Exception {
        mvc.perform(post("/api/v1/jobs").header("X-Workspace-ID", tenant).with(auth(director)).contentType("application/json")
                .content("{\"title\":\"Missing responsible employee\",\"isPublic\":true}")).andExpect(status().isBadRequest());
        jdbc.update("UPDATE iam_memberships SET status='REMOVED' WHERE user_id=? AND tenant_id=?", assignee.getId(), tenant);
        mvc.perform(post("/api/v1/jobs").header("X-Workspace-ID", tenant).with(auth(director)).contentType("application/json")
                .content(json.writeValueAsString(Map.of("title", "Inactive assignee", "isPublic", true, "assignedTo", assignee.getId())))).andExpect(status().isNotFound());
    }

    @Test void membersCanCommentButNotOnPrivateJobsOrWithExpiredMembership() throws Exception {
        Long id = create(true);
        mvc.perform(post("/api/v1/jobs/" + id + "/comments").header("X-Workspace-ID", tenant).with(auth(reader))
                .contentType("application/json").content("{\"comment\":\"  Ready to help  \"}")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/logs/job/" + id).header("X-Workspace-ID", tenant).with(auth(reader)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].comment").value("Ready to help"))
                .andExpect(jsonPath("$.data[0].userId").value(reader.getId()));
        mvc.perform(post("/api/v1/jobs/" + id + "/comments").header("X-Workspace-ID", tenant).with(auth(reader))
                .contentType("application/json").content("{\"comment\":\"   \"}")).andExpect(status().isBadRequest());
        Long privateId = create(false);
        mvc.perform(post("/api/v1/jobs/" + privateId + "/comments").header("X-Workspace-ID", tenant).with(auth(reader))
                .contentType("application/json").content("{\"comment\":\"Private\"}")).andExpect(status().isForbidden());
        jdbc.update("UPDATE iam_memberships SET expires_at=DATE '2020-01-01' WHERE user_id=? AND tenant_id=?", reader.getId(), tenant);
        mvc.perform(post("/api/v1/jobs/" + id + "/comments").header("X-Workspace-ID", tenant).with(auth(reader))
                .contentType("application/json").content("{\"comment\":\"Expired\"}")).andExpect(status().isForbidden());
    }

    @Test void publicUploadsAllowMembersButRejectPrivateJobsAndForeignWorkspaces() throws Exception {
        Long id = create(true);
        MockMultipartFile file = new MockMultipartFile("file", "help.txt", "text/plain", "Contribution".getBytes());
        mvc.perform(multipart("/api/v1/jobs/" + id + "/files").file(file).header("X-Workspace-ID", tenant).with(auth(reader)))
                .andExpect(status().isOk());
        Long privateId = create(false);
        mvc.perform(multipart("/api/v1/jobs/" + privateId + "/files").file(file).header("X-Workspace-ID", tenant).with(auth(reader)))
                .andExpect(status().isForbidden());
        String key = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO ten_tenants(public_id,name,slug,type,logo_url) VALUES(?,?,?,'ORGANIZATION','test.png')", key, key, key);
        Long foreign = jdbc.queryForObject("SELECT id FROM ten_tenants WHERE public_id=?", Long.class, key);
        mvc.perform(get("/api/v1/jobs/" + id).header("X-Workspace-ID", foreign).with(auth(reader))).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/jobs/" + id + "/comments").header("X-Workspace-ID", foreign).with(auth(reader))
                .contentType("application/json").content("{\"comment\":\"Foreign\"}")).andExpect(status().isForbidden());
        // Even a member of both workspaces cannot use a foreign job ID in the other workspace.
        jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status,work_role) VALUES(?,?,'ORG_MEMBER','ACTIVE','MODERATOR')", reader.getId(), foreign);
        mvc.perform(post("/api/v1/jobs/" + id + "/comments").header("X-Workspace-ID", foreign).with(auth(reader))
                .contentType("application/json").content("{\"comment\":\"Foreign\"}")).andExpect(status().isNotFound());
        mvc.perform(multipart("/api/v1/jobs/" + id + "/files").file(file).header("X-Workspace-ID", foreign).with(auth(reader)))
                .andExpect(status().isNotFound());
    }
}
