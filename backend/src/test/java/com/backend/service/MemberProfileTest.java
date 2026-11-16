package com.backend.service;

import com.backend.dto.AuthDtos.LoginReq;
import com.backend.dto.WorkspaceDtos.MemberProfileRequest;
import com.backend.entity.User;
import com.backend.enums.Role;
import com.backend.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class MemberProfileTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired WebApplicationContext context;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;

    private Long tenant() {
        String key = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO ten_tenants(public_id,name,slug,type,logo_url) VALUES(?,?,?,'ORGANIZATION','test.png')", key, "Profile test", key);
        return jdbc.queryForObject("SELECT id FROM ten_tenants WHERE public_id=?", Long.class, key);
    }

    private User member(Long tenantId, Role role, String membershipRole) {
        String email = UUID.randomUUID() + "@example.com";
        User user = users.save(User.builder().username(email).email(email).fullName("Test user").passwordHash("unused").role(role).build());
        jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status) VALUES(?,?,?,'ACTIVE')", user.getId(), tenantId, membershipRole);
        jdbc.update("UPDATE iam_memberships SET work_role=? WHERE user_id=? AND tenant_id=?", role == Role.ADMIN ? "MEMBER" : role.name(), user.getId(), tenantId);
        return user;
    }

    private RequestPostProcessor auth(User user) {
        return authentication(new UsernamePasswordAuthenticationToken(user.getId(), null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole()))));
    }

    private MockMvc mvc() { return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build(); }
    private String path(Long tenantId) { return "/api/v1/workspaces/" + tenantId + "/members"; }

    @Test
    void inactiveDepartmentRejectsNewAssignmentsWithoutLeavingPartialUsers() throws Exception {
        Long tenantId = tenant();
        User director = member(tenantId, Role.DIRECTOR, "ORG_MEMBER");
        jdbc.update("INSERT INTO org_departments(tenant_id,code,name,is_active) VALUES(?,'OLD','Old department',FALSE)", tenantId);
        Long departmentId = jdbc.queryForObject("SELECT id FROM org_departments WHERE tenant_id=?", Long.class, tenantId);
        String email = UUID.randomUUID() + "@example.com";
        String body = json.writeValueAsString(Map.of("fullName", "New worker", "email", email,
                "password", "new-password-123", "platformRole", "WORKER", "departmentId", departmentId, "position", "Accountant"));
        var mvc = mvc();
        mvc.perform(post(path(tenantId) + "/new").with(auth(director)).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isBadRequest());
        assertFalse(users.existsByEmailIgnoreCase(email));
        jdbc.update("UPDATE org_departments SET is_active=TRUE WHERE id=?", departmentId);
        mvc.perform(post(path(tenantId) + "/new").with(auth(director)).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isOk());
        User worker = users.findByUsername(email).orElseThrow();
        mvc.perform(get(path(tenantId) + "/me/employment").with(auth(worker))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.departmentId").value(departmentId))
                .andExpect(jsonPath("$.data.position").value("Accountant"));
        jdbc.update("UPDATE org_departments SET is_active=FALSE WHERE id=?", departmentId);
        var update = new MemberProfileRequest(email, "New worker", email, "99112233", "", "WORKER", true, null, departmentId, "Senior accountant");
        mvc.perform(put(path(tenantId) + "/" + worker.getId() + "/profile").with(auth(director)).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(update))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.position").value("Senior accountant"));
    }

    @Test
    void employmentIsSavedAndVisibleOnlyInTheMatchingWorkspace() throws Exception {
        Long tenantId = tenant();
        Long otherTenant = tenant();
        User director = member(tenantId, Role.DIRECTOR, "ORG_MEMBER");
        User worker = member(tenantId, Role.WORKER, "ORG_MEMBER");
        jdbc.update("INSERT INTO org_departments(tenant_id,code,name) VALUES(?,'FIN','Finance')", tenantId);
        Long departmentId = jdbc.queryForObject("SELECT id FROM org_departments WHERE tenant_id=?", Long.class, tenantId);
        var mvc = mvc();
        var request = new MemberProfileRequest(worker.getUsername(), "Updated Name", worker.getEmail(), "99112233",
                "", "WORKER", true, null, departmentId, " Accountant ");
        mvc.perform(put(path(tenantId) + "/" + worker.getId() + "/profile").with(auth(director))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(request)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.departmentName").value("Finance"))
                .andExpect(jsonPath("$.data.position").value("Accountant"));
        mvc.perform(get(path(tenantId) + "/me/employment").with(auth(worker)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.departmentName").value("Finance"))
                .andExpect(jsonPath("$.data.position").value("Accountant"));
        mvc.perform(get(path(otherTenant) + "/me/employment").with(auth(worker))).andExpect(status().isForbidden());
        jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status) VALUES(?,?,'ORG_MEMBER','ACTIVE')", worker.getId(), otherTenant);
        mvc.perform(get(path(otherTenant) + "/me/employment").with(auth(worker)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.departmentName").isEmpty())
                .andExpect(jsonPath("$.data.position").isEmpty());
        jdbc.update("INSERT INTO org_departments(tenant_id,code,name) VALUES(?,'HR','Human Resources')", otherTenant);
        Long foreignId = jdbc.queryForObject("SELECT id FROM org_departments WHERE tenant_id=?", Long.class, otherTenant);
        var invalid = new MemberProfileRequest(worker.getUsername(), "Invalid update", worker.getEmail(), "99112233",
                "", "WORKER", true, null, foreignId, "Changed");
        mvc.perform(put(path(tenantId) + "/" + worker.getId() + "/profile").with(auth(director))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(invalid))).andExpect(status().isBadRequest());
        assertEquals("Updated Name", users.findById(worker.getId()).orElseThrow().getFullName());
        jdbc.update("DELETE FROM org_departments WHERE id=?", departmentId);
        mvc.perform(get(path(tenantId) + "/me/employment").with(auth(worker)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.departmentId").isEmpty())
                .andExpect(jsonPath("$.data.position").value("Accountant"));
    }
    private String profile(User user, String username, String role, boolean active, String password) throws Exception {
        return json.writeValueAsString(new MemberProfileRequest(username, "Updated Name", user.getEmail(), "99112233", password, role, active, null, null, null));
    }

    @Test
    void directorCreatesMembersWithAllNonAdminUserRolesAndPhoneLogin() throws Exception {
        Long tenantId = tenant();
        var auth = auth(member(tenantId, Role.DIRECTOR, "ORG_MEMBER"));
        var mvc = mvc();
        for (Role role : List.of(Role.DIRECTOR, Role.WORKER, Role.SUPPORTER, Role.MODERATOR)) {
            String username = UUID.randomUUID().toString();
            String email = username + "@example.com";
            mvc.perform(post(path(tenantId) + "/new").with(auth).contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(Map.of("fullName", "New member", "email", email,
                            "phone", "99112233", "username", username, "password", "new-password-123", "platformRole", role.name()))))
                    .andExpect(status().isOk());
            assertEquals(role, users.findByUsername(username).orElseThrow().getRole());
            assertEquals(role.name(), authService.login(new LoginReq(username, "new-password-123"), "127.0.0.1", "test").getUser().getRole());
        }
        mvc.perform(get(path(tenantId) + "/profiles").with(auth)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(5));
    }

    @Test
    void directorEditsProfilePasswordRoleAndOnlySelectedMembershipStatus() throws Exception {
        Long tenantId = tenant();
        Long otherTenant = tenant();
        var auth = auth(member(tenantId, Role.DIRECTOR, "ORG_MEMBER"));
        User target = member(tenantId, Role.MEMBER, "ORG_MEMBER");
        jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status) VALUES(?,?,?,'ACTIVE')", target.getId(), otherTenant, "ORG_MEMBER");
        var mvc = mvc();
        String username = UUID.randomUUID().toString();
        mvc.perform(put(path(tenantId) + "/" + target.getId() + "/profile").with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(profile(target, username, "SUPPORTER", false, "changed-password-123")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.fullName").value("Updated Name"))
                .andExpect(jsonPath("$.data.role").value("SUPPORTER")).andExpect(jsonPath("$.data.isActive").value(false));
        assertTrue(users.findById(target.getId()).orElseThrow().getIsActive());
        assertEquals("ACTIVE", jdbc.queryForObject("SELECT status FROM iam_memberships WHERE user_id=? AND tenant_id=?", String.class, target.getId(), otherTenant));
        assertEquals("MEMBER", authService.login(new LoginReq(username, "changed-password-123"), "127.0.0.1", "test").getUser().getRole());
        assertEquals("SUPPORTER", jdbc.queryForObject("SELECT work_role FROM iam_memberships WHERE user_id=? AND tenant_id=?", String.class, target.getId(), tenantId));
        assertEquals("MEMBER", jdbc.queryForObject("SELECT work_role FROM iam_memberships WHERE user_id=? AND tenant_id=?", String.class, target.getId(), otherTenant));
        mvc.perform(get(path(tenantId) + "/profiles").with(auth)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));
        mvc.perform(put(path(tenantId) + "/" + target.getId() + "/profile").with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(profile(target, username, "WORKER", true, ""))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isActive").value(true));
    }

    @Test
    void adminsOrdinaryMembersAndForeignWorkspacesAreExcluded() throws Exception {
        Long tenantId = tenant();
        var director = member(tenantId, Role.DIRECTOR, "ORG_MEMBER");
        var ordinary = member(tenantId, Role.WORKER, "ORG_MEMBER");
        var admin = member(tenantId, Role.ADMIN, "ORG_MEMBER");
        Long otherTenant = tenant();
        User foreign = member(otherTenant, Role.WORKER, "ORG_MEMBER");
        var mvc = mvc();
        mvc.perform(get(path(tenantId) + "/profiles").with(auth(admin))).andExpect(status().isForbidden());
        mvc.perform(get(path(tenantId) + "/profiles").with(auth(ordinary))).andExpect(status().isForbidden());
        mvc.perform(get(path(otherTenant) + "/profiles").with(auth(director))).andExpect(status().isForbidden());
        mvc.perform(get(path(tenantId) + "/profiles").with(auth(director))).andExpect(jsonPath("$.data.length()").value(2));
        for (User protectedTarget : List.of(admin, foreign)) {
            mvc.perform(put(path(tenantId) + "/" + protectedTarget.getId() + "/profile").with(auth(director)).contentType(MediaType.APPLICATION_JSON)
                    .content(profile(protectedTarget, protectedTarget.getUsername(), "WORKER", true, ""))).andExpect(status().isNotFound());
        }
        mvc.perform(put(path(tenantId) + "/" + ordinary.getId() + "/profile").with(auth(director)).contentType(MediaType.APPLICATION_JSON)
                .content(profile(ordinary, ordinary.getUsername(), "ADMIN", true, ""))).andExpect(status().isBadRequest());
        mvc.perform(post(path(tenantId) + "/new").with(auth(director)).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("fullName", "Admin attempt", "email", UUID.randomUUID() + "@example.com",
                        "password", "new-password-123", "platformRole", "ADMIN")))).andExpect(status().isBadRequest());
        assertEquals(Role.WORKER, users.findById(ordinary.getId()).orElseThrow().getRole());
    }

    @Test
    void ownerAndSelfRoleAreProtectedAndDuplicateLoginCannotBeSaved() throws Exception {
        Long tenantId = tenant();
        User director = member(tenantId, Role.DIRECTOR, "ORG_MEMBER");
        User owner = member(tenantId, Role.MEMBER, "ORG_OWNER");
        User target = member(tenantId, Role.WORKER, "ORG_MEMBER");
        var mvc = mvc();
        mvc.perform(put(path(tenantId) + "/" + owner.getId() + "/profile").with(auth(director)).contentType(MediaType.APPLICATION_JSON)
                .content(profile(owner, owner.getUsername(), "WORKER", true, ""))).andExpect(status().isForbidden());
        mvc.perform(put(path(tenantId) + "/" + director.getId() + "/profile").with(auth(director)).contentType(MediaType.APPLICATION_JSON)
                .content(profile(director, director.getUsername(), "WORKER", true, ""))).andExpect(status().isForbidden());
        mvc.perform(put(path(tenantId) + "/" + target.getId() + "/profile").with(auth(director)).contentType(MediaType.APPLICATION_JSON)
                .content(profile(target, director.getUsername(), "WORKER", true, ""))).andExpect(status().isConflict());
        assertEquals(target.getUsername(), users.findById(target.getId()).orElseThrow().getUsername());
    }
}
