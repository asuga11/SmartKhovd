package com.backend.security;

import com.backend.entity.User;
import com.backend.enums.Role;
import com.backend.repository.UserRepository;
import com.backend.service.WorkspaceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

@SpringBootTest
class WorkspaceWorkRoleTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired WorkspaceService workspaces;
    @Autowired WebApplicationContext context;

    private User director() {
        return users.save(User.builder().username(UUID.randomUUID().toString()).passwordHash("unused")
                .role(Role.DIRECTOR).build());
    }
    private Long workspace(User user, String workRole) {
        String key = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO ten_tenants(public_id,name,slug,type,logo_url) VALUES(?,?,?,'ORGANIZATION','test.png')", key, key, key);
        Long id = jdbc.queryForObject("SELECT id FROM ten_tenants WHERE public_id=?", Long.class, key);
        jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status,work_role) VALUES(?,?,'ORG_MEMBER','ACTIVE',?)", user.getId(), id, workRole);
        return id;
    }
    private RequestPostProcessor auth(User user) {
        return authentication(new UsernamePasswordAuthenticationToken(user.getId(), null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole()))));
    }
    private MockMvc mvc() { return webAppContextSetup(context).apply(springSecurity()).build(); }

    @Test void sameAccountHasDifferentAuthorityInEachWorkspaceAndChangesApplyImmediately() throws Exception {
        User user = director();
        Long managed = workspace(user, "DIRECTOR");
        Long employee = workspace(user, "WORKER");
        var mvc = mvc();
        mvc.perform(post("/api/v1/jobs").with(auth(user)).header("X-Workspace-ID", managed)
                .contentType("application/json").content("{\"title\":\"Allowed\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/jobs").with(auth(user)).header("X-Workspace-ID", employee)
                .contentType("application/json").content("{\"title\":\"Denied\"}"))
                .andExpect(status().isForbidden());
        assertDoesNotThrow(() -> workspaces.ensureCanManageMembers(user.getId(), managed));
        assertThrows(com.backend.exception.ApiException.class, () -> workspaces.ensureCanManageMembers(user.getId(), employee));
        jdbc.update("UPDATE iam_memberships SET work_role='WORKER' WHERE user_id=? AND tenant_id=?", user.getId(), managed);
        mvc.perform(post("/api/v1/jobs").with(auth(user)).header("X-Workspace-ID", managed)
                .contentType("application/json").content("{\"title\":\"Revoked\"}"))
                .andExpect(status().isForbidden());
        assertEquals(Role.DIRECTOR, users.findById(user.getId()).orElseThrow().getRole());
        assertEquals("WORKER", workspaces.listForUser(user.getId()).stream().filter(w -> w.id().equals(employee)).findFirst().orElseThrow().workRole());
    }

    @Test void inferredSingleWorkspaceCannotUseTheGlobalDirectorRole() throws Exception {
        User user = director();
        Long tenant = workspace(user, "WORKER");
        mvc().perform(post("/api/v1/jobs").with(auth(user)).contentType("application/json")
                .content("{\"title\":\"Denied\"}")).andExpect(status().isForbidden());
        assertEquals("WORKER", workspaces.switchTo(user.getId(), tenant).workRole());
    }

    @Test void inactiveAndExpiredMembershipsCannotRetainWorkAuthority() throws Exception {
        User user = director();
        Long tenant = workspace(user, "DIRECTOR");
        jdbc.update("UPDATE iam_memberships SET expires_at=? WHERE user_id=? AND tenant_id=?", java.time.LocalDate.now().minusDays(1), user.getId(), tenant);
        mvc().perform(get("/api/v1/jobs/assignees").with(auth(user)).header("X-Workspace-ID", tenant)).andExpect(status().isForbidden());
        jdbc.update("UPDATE iam_memberships SET expires_at=NULL,status='INACTIVE' WHERE user_id=? AND tenant_id=?", user.getId(), tenant);
        mvc().perform(get("/api/v1/jobs/assignees").with(auth(user)).header("X-Workspace-ID", tenant)).andExpect(status().isForbidden());
    }
}
