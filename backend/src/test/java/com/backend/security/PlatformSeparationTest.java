package com.backend.security;

import com.backend.dto.WorkspaceDtos;
import com.backend.entity.User;
import com.backend.enums.Role;
import com.backend.repository.UserRepository;
import com.backend.service.WorkspaceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "app.upload.workspace-dir=./target/test-workspace-logos")
class PlatformSeparationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired WorkspaceService workspaces;
    @Autowired WebApplicationContext context;
    @Autowired ObjectMapper json;

    private User user(Role role) {
        return users.save(User.builder().username(UUID.randomUUID().toString()).fullName("Separation test")
                .passwordHash(encoder.encode("correct-password" )).role(role).build());
    }
    private Long tenant() {
        String key = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO ten_tenants(public_id,name,slug,type,logo_url) VALUES(?,?,?,'ORGANIZATION','test.png')", key, "Customer", key);
        return jdbc.queryForObject("SELECT id FROM ten_tenants WHERE public_id=?", Long.class, key);
    }
    private void member(User user, Long tenant) {
        jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status,work_role) VALUES(?,?,'ORG_MEMBER','ACTIVE',?)", user.getId(), tenant,
                user.getRole() == Role.ADMIN ? "MEMBER" : user.getRole().name());
    }
    private RequestPostProcessor auth(User user) {
        return authentication(new UsernamePasswordAuthenticationToken(user.getId(), null, List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole()))));
    }
    private MockMvc mvc() { return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build(); }
    private String login(User user) throws Exception { return json.writeValueAsString(Map.of("username", user.getUsername(), "password", "correct-password")); }

    @Test
    void adminUsesPlatformEndpointsInsteadOfLegacyOrErpMemberMutationEndpoints() throws Exception {
        User admin = user(Role.ADMIN);
        User owner = user(Role.DIRECTOR);
        var mvc = mvc();
        for (String type : List.of("ORGANIZATION", "CLUB")) {
            var workspace = workspaces.createWithoutLogo(owner.getId(), new WorkspaceDtos.CreateWorkspaceRequest("Customer " + type, type, null, null));
            String id = workspace.id().toString();
            for (String base : List.of("/api/v1", "/api")) {
                for (String path : List.of("/users", "/workspaces/" + id + "/members", "/workspaces/" + id + "/members/new")) {
                    mvc.perform(post(base + path).with(auth(admin)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                            .andExpect(status().isForbidden());
                }
                for (String path : List.of("/users/" + owner.getId(), "/workspaces/" + id + "/members/" + owner.getId())) {
                    mvc.perform(put(base + path).with(auth(admin)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                            .andExpect(status().isForbidden());
                    mvc.perform(delete(base + path).with(auth(admin))).andExpect(status().isForbidden());
                }
                mvc.perform(get(base + "/workspaces/" + id + "/members").with(auth(admin))).andExpect(status().isOk());
            }
            assertEquals("ACTIVE", jdbc.queryForObject("SELECT status FROM ten_tenants WHERE id=?", String.class, workspace.id()));
            String body = json.writeValueAsString(Map.of("name", "New " + type, "type", type));
            var metadata = new org.springframework.mock.web.MockMultipartFile("workspace", "", "application/json", body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            var logo = new org.springframework.mock.web.MockMultipartFile("logo", "test.png", "image/png",
                    java.util.Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII="));
            mvc.perform(multipart("/api/v1/platform/workspaces").file(metadata).file(logo).with(auth(admin)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.type").value(type));
            String email = UUID.randomUUID() + "@example.com";
            mvc.perform(post("/api/v1/workspaces/" + id + "/members/new").with(auth(owner)).contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(Map.of("email", email, "fullName", "New employee", "password", "correct-password"))))
                    .andExpect(status().isOk());
        }
        mvc.perform(get("/api/v1/platform/users").with(auth(admin))).andExpect(status().isOk());
        for (String path : List.of("/api/v1/organizations", "/api/v1/clubs")) {
            mvc.perform(post(path).with(auth(owner)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/v1/platform/workspaces").with(auth(admin)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnsupportedMediaType());
        mvc.perform(put("/api/v1/auth/me").with(auth(owner)))
                .andExpect(status().isMethodNotAllowed());
    }
    @Test
    void platformAdminEditsAndDeletesAccountsAcrossWorkspacesAndRevokesSessions() throws Exception {
        User admin = user(Role.ADMIN);
        User otherAdmin = user(Role.ADMIN);
        User worker = user(Role.WORKER);
        var mvc = mvc();
        for (String base : List.of("/api/v1", "/api")) {
            User target = user(Role.WORKER);
            Long first = tenant();
            Long second = tenant();
            member(target, first); member(target, second);
            String endpoint = base + "/platform/users/" + target.getId();
            mvc.perform(put(endpoint).contentType(MediaType.APPLICATION_JSON).content("{}")) .andExpect(status().isUnauthorized());
            mvc.perform(put(endpoint).with(auth(worker)).contentType(MediaType.APPLICATION_JSON).content("{}")) .andExpect(status().isForbidden());
            mvc.perform(delete(endpoint).with(auth(worker))).andExpect(status().isForbidden());
            String tokenJson = mvc.perform(post("/api/v1/auth/erp/login").contentType(MediaType.APPLICATION_JSON).content(login(target)))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            String token = json.readTree(tokenJson).path("data").path("accessToken").asText();
            String updatedUsername = "edited-" + UUID.randomUUID();
            mvc.perform(put(endpoint).with(auth(admin)).contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(Map.of("username", updatedUsername, "fullName", "Edited account", "password", "new-password-123", "role", "SUPPORTER"))))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.fullName").value("Edited account"))
                    .andExpect(jsonPath("$.data.role").value("SUPPORTER")).andExpect(jsonPath("$.data.passwordHash").doesNotExist());
            assertTrue(encoder.matches("new-password-123", users.findById(target.getId()).orElseThrow().getPasswordHash()));
            mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
            // A fresh session must also be revoked by deletion.
            String freshLogin = json.writeValueAsString(Map.of("username", updatedUsername, "password", "new-password-123"));
            String freshJson = mvc.perform(post("/api/v1/auth/erp/login").contentType(MediaType.APPLICATION_JSON).content(freshLogin))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            String freshToken = json.readTree(freshJson).path("data").path("accessToken").asText();
            jdbc.update("INSERT INTO jobs(tenant_id,job_code,title,status,is_confirmed,created_by,assigned_to,created_at) VALUES(?,?,'Preserved job','NEW',FALSE,?,?,CURRENT_TIMESTAMP)", first, UUID.randomUUID().toString(), admin.getId(), target.getId());
            mvc.perform(delete(endpoint).with(auth(admin))).andExpect(status().isOk());
            User deleted = users.findById(target.getId()).orElseThrow();
            assertFalse(deleted.getIsActive()); assertNotNull(deleted.getDeletedAt());
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM iam_memberships WHERE user_id=? AND status='ACTIVE'", Integer.class, target.getId()));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM jobs WHERE assigned_to=?", Integer.class, target.getId()));
            mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + freshToken)).andExpect(status().isUnauthorized());
            mvc.perform(post("/api/v1/auth/erp/login").contentType(MediaType.APPLICATION_JSON).content(freshLogin)).andExpect(status().isForbidden());
            mvc.perform(get(base + "/platform/users").with(auth(admin))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[?(@.id == " + target.getId() + ")]").isEmpty());
            mvc.perform(put(endpoint).with(auth(admin)).contentType(MediaType.APPLICATION_JSON).content("{\"isActive\":true}")).andExpect(status().isNotFound());
            mvc.perform(delete(endpoint).with(auth(admin))).andExpect(status().isNotFound());
        }
        mvc.perform(delete("/api/v1/platform/users/" + admin.getId()).with(auth(admin))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/platform/users/" + otherAdmin.getId()).with(auth(admin))).andExpect(status().isForbidden());
        mvc.perform(put("/api/platform/users/" + otherAdmin.getId()).with(auth(admin)).contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\"No\"}")).andExpect(status().isForbidden());
        // An account without any membership can still be managed from All users.
        mvc.perform(put("/api/v1/platform/users/" + worker.getId()).with(auth(admin)).contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\"No workspace\"}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/platform/users/" + worker.getId()).with(auth(admin)).contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/platform/users/" + worker.getId()).with(auth(admin)).contentType(MediaType.APPLICATION_JSON).content("{\"role\":\" admin \"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void creationPersistsSelectedServicesAndCatalogRequiresAdmin() throws Exception {
        User admin = user(Role.ADMIN);
        User owner = user(Role.DIRECTOR);
        var mvc = mvc();
        mvc.perform(get("/api/v1/platform/modules")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/platform/modules").with(auth(owner))).andExpect(status().isForbidden());
        mvc.perform(get("/api/platform/modules").with(auth(admin))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.code == 'CORE')].core").value(org.hamcrest.Matchers.hasItem(true)));
        for (String type : List.of("ORGANIZATION", "CLUB")) {
            String name = "Configured " + UUID.randomUUID();
            String body = json.writeValueAsString(Map.of("name", name, "type", type,
                    "moduleCodes", List.of("JOBS", "MEMBERS", "JOBS", "CORE")));
            var metadata = new org.springframework.mock.web.MockMultipartFile("workspace", "", "application/json", body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            var logo = new org.springframework.mock.web.MockMultipartFile("logo", "test.png", "image/png", new byte[]{1, 2, 3});
            String base = type.equals("ORGANIZATION") ? "/api/v1" : "/api";
            mvc.perform(multipart(base + "/platform/workspaces").file(metadata).file(logo).with(auth(admin))).andExpect(status().isOk());
            Long id = jdbc.queryForObject("SELECT id FROM ten_tenants WHERE name=?", Long.class, name);
            assertEquals(List.of("CORE", "JOBS", "MEMBERS"), jdbc.query("SELECT m.code FROM mod_tenant_modules tm JOIN mod_modules m ON m.id=tm.module_id WHERE tm.tenant_id=? AND tm.status='ENABLED' ORDER BY m.code", (rs, row) -> rs.getString(1), id));
            mvc.perform(get(base + "/platform/workspaces/" + id + "/modules").with(auth(admin)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[?(@.code == 'JOBS')].status").value(org.hamcrest.Matchers.hasItem("ENABLED")))
                    .andExpect(jsonPath("$.data[?(@.code == 'REPORTS')].status").value(org.hamcrest.Matchers.hasItem("DISABLED")));
            mvc.perform(get(base + "/platform/workspaces/" + id + "/modules").with(auth(owner))).andExpect(status().isForbidden());
            String invalidBody = json.writeValueAsString(Map.of("name", name + " Invalid", "type", type, "moduleCodes", List.of("JOBS", "NOT_A_MODULE")));
            var invalidMetadata = new org.springframework.mock.web.MockMultipartFile("workspace", "", "application/json", invalidBody.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            mvc.perform(multipart(base + "/platform/workspaces").file(invalidMetadata).file(logo).with(auth(admin))).andExpect(status().isBadRequest());
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM ten_tenants WHERE name=?", Integer.class, name + " Invalid"));
        }
        var basic = workspaces.createWithoutLogo(admin.getId(), new WorkspaceDtos.CreateWorkspaceRequest("Basic", "CLUB", null, null, List.of()));
        assertEquals(List.of("CORE"), jdbc.query("SELECT m.code FROM mod_tenant_modules tm JOIN mod_modules m ON m.id=tm.module_id WHERE tm.tenant_id=?", (rs, row) -> rs.getString(1), basic.id()));
        var legacy = workspaces.createWithoutLogo(admin.getId(), new WorkspaceDtos.CreateWorkspaceRequest("Legacy", "ORGANIZATION", null, null));
        assertEquals(com.backend.service.ModuleCatalogService.FEATURES.size() + 1,
                jdbc.queryForObject("SELECT COUNT(*) FROM mod_tenant_modules WHERE tenant_id=?", Integer.class, legacy.id()));
        mvc.perform(get("/api/v1/platform/workspaces/9223372036854775807/modules").with(auth(admin))).andExpect(status().isNotFound());
    }

    @Test
    void selectedFeaturesGateCanonicalAndAliasApisAndKeepOtherWorkspacesIndependent() throws Exception {
        User owner = user(Role.DIRECTOR);
        var mvc = mvc();
        var restricted = workspaces.createWithoutLogo(owner.getId(), new WorkspaceDtos.CreateWorkspaceRequest("Jobs only", "ORGANIZATION", null, null, List.of("JOBS")));
        var other = workspaces.createWithoutLogo(owner.getId(), new WorkspaceDtos.CreateWorkspaceRequest("All features", "ORGANIZATION", null, null));
        for (String base : List.of("/api/v1", "/api")) {
            mvc.perform(get(base + "/jobs").with(auth(owner)).header("X-Workspace-ID", restricted.id())).andExpect(status().isOk());
            mvc.perform(get(base + "/requests").with(auth(owner)).header("X-Workspace-ID", restricted.id()))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value("WORKSPACE_FEATURE_DISABLED: REQUESTS"));
            for (String suffix : List.of("/members", "/members/profiles", "/departments", "/overview")) {
                // Explicit path workspace wins over a different, enabled workspace in the header.
                mvc.perform(get(base + "/workspaces/" + restricted.id() + suffix).with(auth(owner)).header("X-Workspace-ID", other.id()))
                        .andExpect(status().isForbidden());
            }
            mvc.perform(get(base + "/requests").with(auth(owner)).header("X-Workspace-ID", other.id())).andExpect(status().isOk());
            mvc.perform(get(base + "/workspaces/" + restricted.id() + "/members/me/employment").with(auth(owner))).andExpect(status().isOk());
        }
        mvc.perform(get("/api/v1/dashboard/overview").with(auth(owner)).header("X-Workspace-ID", restricted.id())).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/dashboard/overview").with(auth(owner)).header("X-Workspace-ID", other.id())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/auth/workspaces").with(auth(owner))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.id == " + restricted.id() + ")].moduleCodes[0]").value(org.hamcrest.Matchers.hasItem("JOBS")));
        var empty = workspaces.createWithoutLogo(owner.getId(), new WorkspaceDtos.CreateWorkspaceRequest("No features", "CLUB", null, null, List.of()));
        mvc.perform(get("/api/jobs").with(auth(owner)).header("X-Workspace-ID", empty.id())).andExpect(status().isForbidden());
        var requests = workspaces.createWithoutLogo(owner.getId(), new WorkspaceDtos.CreateWorkspaceRequest("Requests", "CLUB", null, null, List.of("REQUESTS")));
        mvc.perform(get("/api/jobs").with(auth(owner)).header("X-Workspace-ID", requests.id())).andExpect(status().isForbidden());
        mvc.perform(get("/api/requests").with(auth(owner)).header("X-Workspace-ID", requests.id())).andExpect(status().isOk());
        var reports = workspaces.createWithoutLogo(owner.getId(), new WorkspaceDtos.CreateWorkspaceRequest("Reports", "ORGANIZATION", null, null, List.of("REPORTS")));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM mod_tenant_modules WHERE tenant_id=?", Integer.class, reports.id()));
        mvc.perform(get("/api/v1/workspaces/" + reports.id() + "/overview").with(auth(owner))).andExpect(status().isOk());
        // A single membership must also be gated when the tenant is inferred without a header.
        User sole = user(Role.DIRECTOR);
        var soleWorkspace = workspaces.createWithoutLogo(sole.getId(), new WorkspaceDtos.CreateWorkspaceRequest("Inferred", "CLUB", null, null, List.of()));
        mvc.perform(get("/api/v1/jobs").with(auth(sole))).andExpect(status().isForbidden());
        assertNotNull(soleWorkspace.id());
    }

    @Test
    void eachFeatureIsIndependentAndRequestsAndReportsWorkAlone() throws Exception {
        User owner = user(Role.DIRECTOR);
        var mvc = mvc();
        for (String type : List.of("ORGANIZATION", "CLUB")) {
            for (String feature : com.backend.service.ModuleCatalogService.FEATURES) {
                var workspace = workspaces.createWithoutLogo(owner.getId(), new WorkspaceDtos.CreateWorkspaceRequest("Independent " + feature, type, null, null, List.of(feature)));
                assertEquals(List.of("CORE", feature).stream().sorted().toList(), jdbc.query("SELECT m.code FROM mod_modules m JOIN mod_tenant_modules tm ON tm.module_id=m.id WHERE tm.tenant_id=? ORDER BY m.code", (rs, row) -> rs.getString(1), workspace.id()));
                if (feature.equals("REQUESTS")) {
                    String code = UUID.randomUUID().toString();
                    jdbc.update("INSERT INTO requests(tenant_id,request_code,title,status,requested_by,created_at) VALUES(?,?,?,'NEW',?,CURRENT_TIMESTAMP)", workspace.id(), code, "Standalone request", owner.getId());
                    Long requestId = jdbc.queryForObject("SELECT id FROM requests WHERE request_code=?", Long.class, code);
                    mvc.perform(patch("/api/requests/" + requestId + "/accept").with(auth(owner)).header("X-Workspace-ID", workspace.id())).andExpect(status().isOk())
                            .andExpect(jsonPath("$.data.status").value("ACCEPTED"));
                    assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM jobs WHERE tenant_id=?", Integer.class, workspace.id()));
                    mvc.perform(get("/api/jobs").with(auth(owner)).header("X-Workspace-ID", workspace.id())).andExpect(status().isForbidden());
                }
                if (feature.equals("DEPARTMENTS")) {
                    mvc.perform(get("/api/v1/workspaces/" + workspace.id() + "/departments/managers").with(auth(owner))).andExpect(status().isOk());
                    mvc.perform(get("/api/v1/workspaces/" + workspace.id() + "/members").with(auth(owner))).andExpect(status().isForbidden());
                }
                if (feature.equals("REPORTS")) {
                    String code = UUID.randomUUID().toString();
                    jdbc.update("INSERT INTO jobs(tenant_id,job_code,title,status,is_confirmed,created_by,assigned_to,created_at) VALUES(?,?,'Read-only report job','NEW',FALSE,?,?,CURRENT_TIMESTAMP)", workspace.id(), code, owner.getId(), owner.getId());
                    for (String base : List.of("/api/v1", "/api")) {
                        mvc.perform(get(base + "/reports/data").with(auth(owner)).header("X-Workspace-ID", workspace.id())).andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.jobs.length()").value(0)).andExpect(jsonPath("$.data.requests.length()").value(0));
                        mvc.perform(get(base + "/jobs").with(auth(owner)).header("X-Workspace-ID", workspace.id())).andExpect(status().isForbidden());
                        mvc.perform(get(base + "/requests").with(auth(owner)).header("X-Workspace-ID", workspace.id())).andExpect(status().isForbidden());
                    }
                    if (type.equals("ORGANIZATION")) {
                        mvc.perform(get("/api/v1/workspaces/" + workspace.id() + "/overview").with(auth(owner)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.jobs.length()").value(0))
                                .andExpect(jsonPath("$.data.requests.length()").value(0))
                                .andExpect(jsonPath("$.data.departments.length()").value(0))
                                .andExpect(jsonPath("$.data.members.length()").value(0));
                    }
                } else {
                    mvc.perform(get("/api/v1/reports/data").with(auth(owner)).header("X-Workspace-ID", workspace.id())).andExpect(status().isForbidden());
                }
            }
        }
    }

    @Test
    void onlyAdminCanDeleteOrganizationsAndClubsAndDeletedWorkspacesLoseAccess() throws Exception {
        User admin = user(Role.ADMIN);
        User owner = user(Role.DIRECTOR);
        Long other = tenant();
        member(owner, other);
        var mvc = mvc();
        for (String type : List.of("ORGANIZATION", "CLUB")) {
            var workspace = workspaces.createWithoutLogo(owner.getId(), new WorkspaceDtos.CreateWorkspaceRequest("Delete " + type, type, null, null));
            Long id = workspace.id();
            jdbc.update("INSERT INTO org_departments(tenant_id,code,name) VALUES(?,'TEST','Retained department')", id);
            String base = type.equals("ORGANIZATION") ? "/api/v1" : "/api";
            String endpoint = base + "/platform/workspaces/" + id;
            mvc.perform(delete(endpoint)).andExpect(status().isUnauthorized());
            mvc.perform(delete(endpoint).with(auth(owner))).andExpect(status().isForbidden());
            assertThrows(com.backend.exception.ApiException.class, () -> workspaces.delete(owner.getId(), id));
            assertEquals("ACTIVE", jdbc.queryForObject("SELECT status FROM ten_tenants WHERE id=?", String.class, id));
            mvc.perform(delete(endpoint).with(auth(admin))).andExpect(status().isOk());
            assertEquals("DELETED", jdbc.queryForObject("SELECT status FROM ten_tenants WHERE id=?", String.class, id));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM iam_memberships WHERE tenant_id=? AND status='ACTIVE'", Integer.class, id));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM org_departments WHERE tenant_id=?", Integer.class, id));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_logs WHERE tenant_id=? AND actor_user_id=? AND action='TENANT_DELETED'", Integer.class, id, admin.getId()));
            assertTrue(workspaces.listForUser(admin.getId()).stream().noneMatch(item -> item.id().equals(id)));
            assertTrue(workspaces.listForUser(owner.getId()).stream().noneMatch(item -> item.id().equals(id)));
            mvc.perform(post(base + "/workspaces/" + id + "/switch").with(auth(owner))).andExpect(status().isForbidden());
            mvc.perform(get(base + "/jobs").with(auth(owner)).header("X-Workspace-ID", id)).andExpect(status().isForbidden());
            mvc.perform(get(base + "/workspaces/" + id + "/members").with(auth(admin))).andExpect(status().isNotFound());
            mvc.perform(delete(endpoint).with(auth(admin))).andExpect(status().isNotFound());
            mvc.perform(get(base + "/jobs").with(auth(owner)).header("X-Workspace-ID", other)).andExpect(status().isOk());
            assertTrue(users.findById(owner.getId()).orElseThrow().getIsActive());
        }
        mvc.perform(delete("/api/v1/platform/workspaces/9223372036854775807").with(auth(admin))).andExpect(status().isNotFound());
        assertEquals("ACTIVE", jdbc.queryForObject("SELECT status FROM ten_tenants WHERE id=?", String.class, other));
    }

    @Test
    void adminDirectoryShowsUsersWithoutWorkspaceAndAdminCreationIsRemoved() throws Exception {
        User admin = user(Role.ADMIN);
        User worker = user(Role.WORKER);
        User inactive = user(Role.MEMBER);
        inactive.setIsActive(false); users.saveAndFlush(inactive);
        Long own = tenant();
        member(worker, own);
        var mvc = mvc();
        mvc.perform(get("/api/v1/platform/users")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/platform/users").with(auth(worker))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/platform/users").with(auth(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.id == " + worker.getId() + ")].username").value(org.hamcrest.Matchers.hasItem(worker.getUsername())))
                .andExpect(jsonPath("$.data[?(@.id == " + inactive.getId() + ")].username").value(org.hamcrest.Matchers.hasItem(inactive.getUsername())))
                .andExpect(jsonPath("$.data[?(@.id == " + admin.getId() + ")].role").value(org.hamcrest.Matchers.hasItem("ADMIN")))
                .andExpect(jsonPath("$.data[*].passwordHash").doesNotExist());
        mvc.perform(get("/api/v1/platform/users").with(auth(admin)).header("X-Workspace-ID", own))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(worker.getId()));
        mvc.perform(post("/api/v1/platform/admins").with(auth(admin)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }
    @Test
    void adminCreatesErpUsersInTheSelectedOrganizationOrClub() throws Exception {
        User admin = user(Role.ADMIN);
        var mvc = mvc();
        for (String type : List.of("ORGANIZATION", "CLUB")) {
            var workspace = workspaces.createWithoutLogo(admin.getId(), new WorkspaceDtos.CreateWorkspaceRequest("New customer " + type, type, null, null));
            String username = "new-worker-" + UUID.randomUUID();
            String body = json.writeValueAsString(Map.of("username", username, "fullName", "New user", "email", username + "@example.com",
                    "password", "correct-password", "role", "WORKER", "workspaceIds", List.of(workspace.id())));
            String base = type.equals("ORGANIZATION") ? "/api/v1" : "/api";
            mvc.perform(post(base + "/platform/users").with(auth(admin)).header("X-Workspace-ID", workspace.id())
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.role").value("WORKER"))
                    .andExpect(jsonPath("$.data.passwordHash").doesNotExist());
            User created = users.findByUsername(username).orElseThrow();
            assertTrue(encoder.matches("correct-password", created.getPasswordHash()));
            assertEquals(type.equals("ORGANIZATION") ? "ORG_MEMBER" : "CLUB_MEMBER", jdbc.queryForObject(
                    "SELECT role FROM iam_memberships WHERE user_id=? AND tenant_id=?", String.class, created.getId(), workspace.id()));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM iam_memberships WHERE user_id=?", Integer.class, admin.getId()));
            mvc.perform(post(base + "/auth/erp/login").contentType(MediaType.APPLICATION_JSON).content(login(created)))
                    .andExpect(status().isOk());
            mvc.perform(post(base + "/platform/users").with(auth(admin)).header("X-Workspace-ID", workspace.id())
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isConflict());
        }
    }

    @Test
    void creatingErpUsersRequiresAdminAndAnExplicitValidWorkspaceSelection() throws Exception {
        User admin = user(Role.ADMIN);
        User worker = user(Role.WORKER);
        Long own = tenant();
        Long other = tenant();
        String username = "rejected-worker-" + UUID.randomUUID();
        String body = json.writeValueAsString(Map.of("username", username, "password", "correct-password", "role", "WORKER", "workspaceIds", List.of(own)));
        var mvc = mvc();
        mvc.perform(post("/api/v1/platform/users").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/platform/users").with(auth(worker)).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/platform/users").with(auth(admin)).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/platform/users").with(auth(admin)).header("X-Workspace-ID", other)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        assertFalse(users.existsByUsername(username));
    }

    @Test
    void unknownPlatformRoutesReturn404InsteadOfInternalServerErrors() throws Exception {
        User admin = user(Role.ADMIN);
        mvc().perform(get("/api/v1/platform/does-not-exist").with(auth(admin)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("NOT_FOUND"));
    }

    @Test
    void loginPagesAcceptOnlyTheirOwnAccountTypeAndDoNotIssueTokensForWrongArea() throws Exception {
        User admin = user(Role.ADMIN);
        User worker = user(Role.WORKER);
        var mvc = mvc();
        mvc.perform(post("/api/v1/auth/admin/login").contentType(MediaType.APPLICATION_JSON).content(login(worker))).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/erp/login").contentType(MediaType.APPLICATION_JSON).content(login(admin))).andExpect(status().isForbidden());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM auth_tokens WHERE user_id=? AND token_type='ACCESS'", Integer.class, admin.getId()));
        mvc.perform(post("/api/v1/auth/admin/login").contentType(MediaType.APPLICATION_JSON).content(login(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.user.role").value("ADMIN"));
        mvc.perform(post("/api/auth/erp/login").contentType(MediaType.APPLICATION_JSON).content(login(worker)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.user.role").value("WORKER"));
    }

    @Test
    void administratorCannotEnterCustomerOperationsEvenWithACustomerWorkspaceHeader() throws Exception {
        Long tenant = tenant();
        User admin = user(Role.ADMIN);
        var mvc = mvc();
        for (String path : List.of("/api/v1/jobs", "/api/jobs", "/api/v1/requests", "/api/requests", "/api/v1/departments",
                "/api/v1/dashboard/overview", "/api/v1/files/1/download", "/api/v1/logs/job/1",
                "/api/v1/workspaces/" + tenant + "/overview", "/api/v1/workspaces/" + tenant + "/departments",
                "/api/v1/workspaces/" + tenant + "/members/me/employment")) {
            mvc.perform(get(path).with(auth(admin)).header("X-Workspace-ID", tenant)).andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/v1/jobs").with(auth(admin)).header("X-Workspace-ID", tenant)
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Forbidden\"}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/platform/overview").with(auth(admin))).andExpect(status().isOk());
        mvc.perform(get("/api/platform/workspaces").with(auth(admin))).andExpect(status().isOk());
    }

    @Test
    void customerAccountsCannotAccessPlatformAndTheirDirectoryContainsOnlyTheirMemberships() throws Exception {
        Long own = tenant();
        tenant();
        User director = user(Role.DIRECTOR); member(director, own);
        var mvc = mvc();
        for (String path : List.of("/api/v1/platform/overview", "/api/platform/workspaces", "/api/v1/platform/users", "/api/v1/users")) {
            mvc.perform(get(path).with(auth(director)).header("X-Workspace-ID", own)).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/v1/jobs").with(auth(director)).header("X-Workspace-ID", own)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/workspaces/directory").with(auth(director)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1)).andExpect(jsonPath("$.data[0].id").value(own));
    }

    @Test
    void platformProvisioningDoesNotMakeTheAdminAnEmployeeAndCannotPromoteErpAccountsToPlatformAdmin() throws Exception {
        User admin = user(Role.ADMIN);
        var workspace = workspaces.createWithoutLogo(admin.getId(), new WorkspaceDtos.CreateWorkspaceRequest("Provisioned customer", "ORGANIZATION", null, null));
        assertEquals("PLATFORM_ADMIN", workspace.role());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM iam_memberships WHERE tenant_id=? AND user_id=?", Integer.class, workspace.id(), admin.getId()));
        User director = user(Role.DIRECTOR); member(director, workspace.id());
        member(admin, workspace.id()); // Old deployments can retain historical administrator memberships.
        var mvc = mvc();
        mvc.perform(get("/api/v1/platform/users").with(auth(admin)).header("X-Workspace-ID", workspace.id()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1)).andExpect(jsonPath("$.data[0].role").value("DIRECTOR"));
        String body = json.writeValueAsString(Map.of("username", UUID.randomUUID().toString(), "password", "new-password-123", "role", "ADMIN", "workspaceIds", List.of(workspace.id())));
        mvc.perform(post("/api/v1/platform/users").with(auth(admin)).header("X-Workspace-ID", workspace.id())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/platform/users/" + director.getId()).with(auth(admin)).header("X-Workspace-ID", workspace.id())
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}")).andExpect(status().isForbidden());
        assertEquals(Role.DIRECTOR, users.findById(director.getId()).orElseThrow().getRole());
        mvc.perform(post("/api/v1/workspaces/" + workspace.id() + "/join").with(auth(admin))).andExpect(status().isForbidden());
    }
}
