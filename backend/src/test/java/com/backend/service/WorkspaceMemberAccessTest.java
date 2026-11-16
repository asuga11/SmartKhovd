package com.backend.service;

import com.backend.entity.User;
import com.backend.enums.Role;
import com.backend.exception.ApiException;
import com.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.http.MediaType;

import java.time.LocalDate;
import java.util.UUID;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class WorkspaceMemberAccessTest {
    @Autowired WorkspaceService workspaces;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;
    @Autowired WebApplicationContext context;
    @Autowired AuthService authService;

    private Long tenant() {
        String key = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO ten_tenants(public_id,name,slug,type,logo_url) VALUES(?,?,?,'ORGANIZATION',?)",
                key, "Member access test", key, "test.png");
        return jdbc.queryForObject("SELECT id FROM ten_tenants WHERE public_id=?", Long.class, key);
    }

    private User user(Role role) {
        String email = UUID.randomUUID() + "@example.com";
        return users.save(User.builder().username(email).email(email).fullName("Test member")
                .passwordHash("unused").role(role).build());
    }

    private void member(User user, Long tenantId, String role) {
        jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status) VALUES(?,?,?,'ACTIVE')",
                user.getId(), tenantId, role);
        jdbc.update("UPDATE iam_memberships SET work_role=? WHERE user_id=? AND tenant_id=?", user.getRole() == Role.ADMIN ? "MEMBER" : user.getRole().name(), user.getId(), tenantId);
    }

    @Test
    void directorCanListAddUpdateAndRemoveMembersInTheirWorkspace() {
        Long tenantId = tenant();
        User director = user(Role.DIRECTOR);
        User target = user(Role.MEMBER);
        member(director, tenantId, "ORG_MEMBER");

        workspaces.addMember(director.getId(), tenantId, target.getEmail(), "ORG_MEMBER", null);
        assertTrue(workspaces.listMembers(director.getId(), tenantId).stream()
                .anyMatch(m -> m.userId().equals(target.getId())));
        LocalDate expires = LocalDate.now().plusDays(30);
        var updated = workspaces.updateMember(director.getId(), tenantId, target.getId(), "HR_MANAGER", expires);
        assertEquals("HR_MANAGER", updated.role());
        assertEquals(expires, updated.expiresAt());
        workspaces.removeMember(director.getId(), tenantId, target.getId());
        assertFalse(workspaces.listMembers(director.getId(), tenantId).stream()
                .anyMatch(m -> m.userId().equals(target.getId())));
    }

    @Test
    void directorCannotManageOtherWorkspacesOrUseExpiredMembership() {
        Long ownTenant = tenant();
        Long otherTenant = tenant();
        User director = user(Role.DIRECTOR);
        User target = user(Role.MEMBER);
        member(director, ownTenant, "ORG_MEMBER");
        member(target, otherTenant, "ORG_MEMBER");

        assertEquals(403, assertThrows(ApiException.class,
                () -> workspaces.listMembers(director.getId(), otherTenant)).getStatus());
        assertEquals(403, assertThrows(ApiException.class, () -> workspaces.addMember(
                director.getId(), otherTenant, target.getEmail(), "ORG_MEMBER", null)).getStatus());
        assertEquals(403, assertThrows(ApiException.class, () -> workspaces.updateMember(
                director.getId(), otherTenant, target.getId(), "ORG_ADMIN", null)).getStatus());
        assertEquals(403, assertThrows(ApiException.class, () -> workspaces.removeMember(
                director.getId(), otherTenant, target.getId())).getStatus());

        jdbc.update("UPDATE iam_memberships SET expires_at=? WHERE user_id=? AND tenant_id=?",
                LocalDate.now().minusDays(1), director.getId(), ownTenant);
        assertEquals(403, assertThrows(ApiException.class,
                () -> workspaces.listMembers(director.getId(), ownTenant)).getStatus());
    }

    @Test
    void ordinaryMembersRemainRestrictedAndOwnersAreProtected() {
        Long tenantId = tenant();
        User director = user(Role.DIRECTOR);
        User worker = user(Role.WORKER);
        User owner = user(Role.MEMBER);
        member(director, tenantId, "ORG_MEMBER");
        member(worker, tenantId, "ORG_MEMBER");
        member(owner, tenantId, "ORG_OWNER");

        assertEquals(403, assertThrows(ApiException.class,
                () -> workspaces.listMembers(worker.getId(), tenantId)).getStatus());
        assertEquals(403, assertThrows(ApiException.class, () -> workspaces.updateMember(
                director.getId(), tenantId, owner.getId(), "ORG_MEMBER", null)).getStatus());
        assertEquals(403, assertThrows(ApiException.class, () -> workspaces.removeMember(
                director.getId(), tenantId, owner.getId())).getStatus());
    }

    @Test
    void directorCanManageMembersThroughTheActualWorkspaceApi() throws Exception {
        Long tenantId = tenant();
        User director = user(Role.DIRECTOR);
        User target = user(Role.MEMBER);
        member(director, tenantId, "ORG_MEMBER");
        member(target, tenantId, "ORG_MEMBER");
        var auth = authentication(new UsernamePasswordAuthenticationToken(director.getId(), null,
                List.of(new SimpleGrantedAuthority("ROLE_DIRECTOR"))));
        var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        String path = "/api/v1/workspaces/" + tenantId + "/members";

        mvc.perform(get(path).with(auth)).andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        mvc.perform(put(path + "/" + target.getId()).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"ORG_ADMIN\",\"expiresAt\":null}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.role").value("ORG_ADMIN"));
        mvc.perform(delete(path + "/" + target.getId()).with(auth)).andExpect(status().isOk());
        assertFalse(workspaces.listMembers(director.getId(), tenantId).stream()
                .anyMatch(m -> m.userId().equals(target.getId())));
    }

    @Test
    void workspaceApiRejectsDirectorFromAnotherOrganization() throws Exception {
        Long tenantId = tenant();
        User director = user(Role.DIRECTOR);
        User target = user(Role.MEMBER);
        member(director, tenant(), "ORG_MEMBER");
        member(target, tenantId, "ORG_MEMBER");
        var auth = authentication(new UsernamePasswordAuthenticationToken(director.getId(), null,
                List.of(new SimpleGrantedAuthority("ROLE_DIRECTOR"))));
        var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        String path = "/api/v1/workspaces/" + tenantId + "/members";
        mvc.perform(get(path).with(auth)).andExpect(status().isForbidden());
        mvc.perform(put(path + "/" + target.getId()).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"ORG_ADMIN\"}")).andExpect(status().isForbidden());
        mvc.perform(delete(path + "/" + target.getId()).with(auth)).andExpect(status().isForbidden());
    }

    private String newMemberBody(String email, String role, String password) throws Exception {
        return context.getBean(com.fasterxml.jackson.databind.ObjectMapper.class).writeValueAsString(
                java.util.Map.of("fullName", "New Member", "email", email, "phone", "99112233",
                        "password", password, "role", role));
    }

    @Test
    void directorCreatesNewMemberWhoCanLogin() throws Exception {
        Long tenantId = tenant();
        User director = user(Role.DIRECTOR);
        member(director, tenantId, "ORG_MEMBER");
        String email = UUID.randomUUID() + "@example.com";
        var auth = authentication(new UsernamePasswordAuthenticationToken(director.getId(), null,
                List.of(new SimpleGrantedAuthority("ROLE_DIRECTOR"))));
        var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(post("/api/v1/workspaces/" + tenantId + "/members/new").with(auth)
                .contentType(MediaType.APPLICATION_JSON).content(newMemberBody(email, "ORG_MEMBER", "new-password-123")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.email").value(email))
                .andExpect(jsonPath("$.data.role").value("ORG_MEMBER"))
                .andExpect(jsonPath("$.data.password").doesNotExist());
        User created = users.findByUsername(email).orElseThrow();
        assertEquals(Role.MEMBER, created.getRole());
        assertNotEquals("new-password-123", created.getPasswordHash());
        assertEquals(director.getId(), created.getCreatedBy());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM iam_memberships WHERE user_id=? AND tenant_id=?",
                Integer.class, created.getId(), tenantId));
        var login = authService.login(new com.backend.dto.AuthDtos.LoginReq(email, "new-password-123"), "127.0.0.1", "test");
        assertEquals(created.getId(), login.getUser().getId());
        assertNotNull(login.getAccessToken());
    }

    @Test
    void creationRejectsOtherTenantsOrdinaryMembersAndInvalidRolesWithoutSavingUser() throws Exception {
        Long tenantId = tenant();
        User director = user(Role.DIRECTOR);
        User worker = user(Role.WORKER);
        member(director, tenantId, "ORG_MEMBER");
        member(worker, tenantId, "ORG_MEMBER");
        var directorAuth = authentication(new UsernamePasswordAuthenticationToken(director.getId(), null,
                List.of(new SimpleGrantedAuthority("ROLE_DIRECTOR"))));
        var workerAuth = authentication(new UsernamePasswordAuthenticationToken(worker.getId(), null,
                List.of(new SimpleGrantedAuthority("ROLE_WORKER"))));
        var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        String email = UUID.randomUUID() + "@example.com";
        String body = newMemberBody(email, "ORG_MEMBER", "new-password-123");
        mvc.perform(post("/api/v1/workspaces/" + tenant() + "/members/new").with(directorAuth)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/workspaces/" + tenantId + "/members/new").with(workerAuth)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/workspaces/" + tenantId + "/members/new").with(directorAuth)
                .contentType(MediaType.APPLICATION_JSON).content(newMemberBody(email, "ADMIN", "new-password-123")))
                .andExpect(status().isBadRequest());
        assertFalse(users.existsByUsername(email));
        assertFalse(users.existsByEmailIgnoreCase(email));
    }

    @Test
    void creationRejectsRegisteredEmailAndShortPassword() throws Exception {
        Long tenantId = tenant();
        User director = user(Role.DIRECTOR);
        User existing = user(Role.MEMBER);
        member(director, tenantId, "ORG_MEMBER");
        var auth = authentication(new UsernamePasswordAuthenticationToken(director.getId(), null,
                List.of(new SimpleGrantedAuthority("ROLE_DIRECTOR"))));
        var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        String path = "/api/v1/workspaces/" + tenantId + "/members/new";
        mvc.perform(post(path).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(newMemberBody(existing.getEmail().toUpperCase(java.util.Locale.ROOT), "ORG_MEMBER", "new-password-123")))
                .andExpect(status().isConflict());
        String email = UUID.randomUUID() + "@example.com";
        mvc.perform(post(path).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(newMemberBody(email, "ORG_MEMBER", "short"))).andExpect(status().isBadRequest());
        assertFalse(users.existsByUsername(email));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM iam_memberships WHERE user_id=? AND tenant_id=?",
                Integer.class, existing.getId(), tenantId));
    }
}
