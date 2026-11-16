package com.backend.service;

import com.backend.dto.OrganizationDepartmentDtos.Request;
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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class OrganizationDepartmentTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired WebApplicationContext context;
    @Autowired ObjectMapper json;

    private Long workspace(String type) {
        String key = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO ten_tenants(public_id,name,slug,type,logo_url) VALUES(?,?,?,?,?)",
                key, "Organization test", key, type, "test.png");
        return jdbc.queryForObject("SELECT id FROM ten_tenants WHERE public_id=?", Long.class, key);
    }

    private Long member(Long workspaceId, Role platformRole, String membershipRole) {
        Long id = users.save(User.builder().username(UUID.randomUUID().toString()).passwordHash("unused")
                .role(platformRole).build()).getId();
        jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status) VALUES(?,?,?,'ACTIVE')", id, workspaceId, membershipRole);
        jdbc.update("UPDATE iam_memberships SET work_role=? WHERE user_id=? AND tenant_id=?", platformRole == Role.ADMIN ? "MEMBER" : platformRole.name(), id, workspaceId);
        return id;
    }

    private RequestPostProcessor auth(Long id, Role role) {
        return authentication(new UsernamePasswordAuthenticationToken(id, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    private MockMvc mvc() { return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build(); }
    private String path(Long workspaceId) { return "/api/v1/workspaces/" + workspaceId + "/departments"; }
    private String body(String code, String name, boolean active) throws Exception {
        return json.writeValueAsString(new Request(code, name, "Description", active, null));
    }

    @Test
    void directorCreatesEditsListsAndDeletesOrganizationDepartments() throws Exception {
        Long workspaceId = workspace("ORGANIZATION");
        var auth = auth(member(workspaceId, Role.DIRECTOR, "ORG_MEMBER"), Role.DIRECTOR);
        var mvc = mvc();
        var result = mvc.perform(post(path(workspaceId)).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(body(" hr ", " Human Resources ", true)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.code").value("HR"))
                .andExpect(jsonPath("$.data.name").value("Human Resources")).andReturn();
        long id = json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
        mvc.perform(get(path(workspaceId)).with(auth)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
        mvc.perform(put(path(workspaceId) + "/" + id).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(body("HR", "HR department", false))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isActive").value(false));
        mvc.perform(delete(path(workspaceId) + "/" + id).with(auth)).andExpect(status().isOk());
        mvc.perform(get(path(workspaceId)).with(auth)).andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void codesAreUniquePerOrganizationAndForeignDepartmentIdsAreRejected() throws Exception {
        Long first = workspace("ORGANIZATION");
        Long second = workspace("ORGANIZATION");
        Long director = member(first, Role.DIRECTOR, "ORG_MEMBER");
        jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status) VALUES(?,?,?,'ACTIVE')", director, second, "ORG_MEMBER");
        jdbc.update("UPDATE iam_memberships SET work_role='DIRECTOR' WHERE user_id=? AND tenant_id=?", director, second);
        var auth = auth(director, Role.DIRECTOR);
        var mvc = mvc();
        var created = mvc.perform(post(path(first)).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(body("HR", "Human Resources", true))).andExpect(status().isOk()).andReturn();
        long id = json.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();
        mvc.perform(post(path(first)).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(body("HR", "Duplicate code", true))).andExpect(status().isConflict());
        mvc.perform(post(path(first)).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(body("HR2", "Human Resources", true))).andExpect(status().isConflict());
        mvc.perform(get(path(second)).with(auth)).andExpect(jsonPath("$.data.length()").value(0));
        mvc.perform(put(path(second) + "/" + id).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(body("HR", "Wrong organization", true))).andExpect(status().isNotFound());
        mvc.perform(delete(path(second) + "/" + id).with(auth)).andExpect(status().isNotFound());
        mvc.perform(post(path(second)).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(body("HR", "Human Resources", true))).andExpect(status().isOk());
    }

    @Test
    void ordinaryMembersAndUnrelatedDirectorsCannotManageDepartments() throws Exception {
        Long workspaceId = workspace("ORGANIZATION");
        var ordinary = auth(member(workspaceId, Role.MEMBER, "ORG_MEMBER"), Role.MEMBER);
        var unrelated = auth(member(workspace("ORGANIZATION"), Role.DIRECTOR, "ORG_MEMBER"), Role.DIRECTOR);
        var mvc = mvc();
        mvc.perform(get(path(workspaceId)).with(ordinary)).andExpect(status().isOk());
        mvc.perform(get(path(workspaceId)).with(unrelated)).andExpect(status().isForbidden());
        for (var auth : List.of(ordinary, unrelated)) {
            mvc.perform(post(path(workspaceId)).with(auth).contentType(MediaType.APPLICATION_JSON)
                    .content(body("HR", "Human Resources", true))).andExpect(status().isForbidden());
            mvc.perform(put(path(workspaceId) + "/1").with(auth).contentType(MediaType.APPLICATION_JSON)
                    .content(body("HR", "Human Resources", true))).andExpect(status().isForbidden());
            mvc.perform(delete(path(workspaceId) + "/1").with(auth)).andExpect(status().isForbidden());
        }
    }

    @Test
    void ordinaryMembersSeeOnlyDepartmentsInTheirOwnActiveOrganizationOrClub() throws Exception {
        var mvc = mvc();
        for (String type : List.of("ORGANIZATION", "CLUB")) {
            Long own = workspace(type);
            Long other = workspace(type);
            Long id = member(own, Role.WORKER, type.equals("CLUB") ? "CLUB_MEMBER" : "ORG_MEMBER");
            jdbc.update("INSERT INTO org_departments(tenant_id,code,name,is_active) VALUES(?,?,?,TRUE)", own, "OWN", "Own department");
            jdbc.update("INSERT INTO org_departments(tenant_id,code,name,is_active) VALUES(?,?,?,TRUE)", other, "OTHER", "Foreign department");
            for (String prefix : List.of("/api/v1/workspaces/", "/api/workspaces/")) {
                mvc.perform(get(prefix + own + "/departments").with(auth(id, Role.WORKER)))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1))
                        .andExpect(jsonPath("$.data[0].code").value("OWN"));
                mvc.perform(get(prefix + other + "/departments").with(auth(id, Role.WORKER))).andExpect(status().isForbidden());
            }
            jdbc.update("UPDATE iam_memberships SET status='INACTIVE' WHERE user_id=? AND tenant_id=?", id, own);
            mvc.perform(get(path(own)).with(auth(id, Role.WORKER))).andExpect(status().isForbidden());
        }
    }

    @Test
    void ownersCanCreateDepartmentsInOrganizationsAndClubsButBlankNamesAreRejected() throws Exception {
        Long workspaceId = workspace("ORGANIZATION");
        var owner = auth(member(workspaceId, Role.MEMBER, "ORG_OWNER"), Role.MEMBER);
        var mvc = mvc();
        mvc.perform(post(path(workspaceId)).with(owner).contentType(MediaType.APPLICATION_JSON)
                .content(body("FIN", "Finance", true))).andExpect(status().isOk());
        mvc.perform(post(path(workspaceId)).with(owner).contentType(MediaType.APPLICATION_JSON)
                .content(body("BLANK", "   ", true))).andExpect(status().isBadRequest());
        Long clubId = workspace("CLUB");
        var clubOwner = auth(member(clubId, Role.MEMBER, "CLUB_OWNER"), Role.MEMBER);
        mvc.perform(post(path(clubId)).with(clubOwner).contentType(MediaType.APPLICATION_JSON)
                .content(body("HR", "Human Resources", true))).andExpect(status().isOk());
    }

    @Test
    void directorsManageOnlyTheirOwnOrganizationAndClubWhileAdminsCannotManageDepartments() throws Exception {
        var mvc = mvc();
        for (String type : List.of("ORGANIZATION", "CLUB")) {
            Long own = workspace(type);
            Long foreign = workspace(type);
            Long director = member(own, Role.DIRECTOR, type.equals("CLUB") ? "CLUB_MEMBER" : "ORG_MEMBER");
            var manager = auth(director, Role.DIRECTOR);
            var platformAdmin = auth(member(own, Role.ADMIN, "ORG_MEMBER"), Role.ADMIN);
            var result = mvc.perform(post(path(own)).with(manager).contentType(MediaType.APPLICATION_JSON)
                    .content(body("HR", "Own department", true))).andExpect(status().isOk()).andReturn();
            long id = json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
            for (String base : List.of("/api/v1/workspaces/", "/api/workspaces/")) {
                mvc.perform(post(base + foreign + "/departments").with(manager).header("X-Workspace-ID", own)
                        .contentType(MediaType.APPLICATION_JSON).content(body("HR", "Foreign department", true)))
                        .andExpect(status().isForbidden());
                mvc.perform(put(base + foreign + "/departments/" + id).with(manager).contentType(MediaType.APPLICATION_JSON)
                        .content(body("HR", "Foreign update", true))).andExpect(status().isForbidden());
                mvc.perform(post(base + own + "/departments").with(platformAdmin).contentType(MediaType.APPLICATION_JSON)
                        .content(body("ADMIN", "Admin department", true))).andExpect(status().isForbidden());
            }
            jdbc.update("UPDATE iam_memberships SET expires_at=? WHERE user_id=? AND tenant_id=?", java.time.LocalDate.now().minusDays(1), director, own);
            mvc.perform(post(path(own)).with(manager).contentType(MediaType.APPLICATION_JSON)
                    .content(body("EXPIRED", "Expired member", true))).andExpect(status().isForbidden());
            for (String base : List.of("/api/v1/workspaces", "/api/workspaces", "/api/v1/platform/workspaces")) {
                mvc.perform(post(base).with(manager).contentType(MediaType.APPLICATION_JSON).content("{}"))
                        .andExpect(status().isForbidden());
            }
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM org_departments WHERE tenant_id=?", Integer.class, foreign));
        }
    }

    @Test
    void departmentManagerHeadingIsCustomizableSeparatelyFromThePersonsName() throws Exception {
        Long workspaceId = workspace("ORGANIZATION");
        var auth = auth(member(workspaceId, Role.DIRECTOR, "ORG_MEMBER"), Role.DIRECTOR);
        var mvc = mvc();
        var result = mvc.perform(post(path(workspaceId)).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new Request("ADMIN", "Захиргаа", "", true, null, "Цэдэнбал Пүрэвсүрэн", "  Захирал  "))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.managerTitle").value("Захирал"))
                .andExpect(jsonPath("$.data.managerName").value("Цэдэнбал Пүрэвсүрэн")).andReturn();
        long id = json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
        assertEquals("Захирал", jdbc.queryForObject("SELECT manager_title FROM org_departments WHERE id=?", String.class, id));
        mvc.perform(get(path(workspaceId)).with(auth)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].managerTitle").value("Захирал"));
        mvc.perform(put(path(workspaceId) + "/" + id).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new Request("ADMIN", "Захиргаа", "", true, null, "Цэдэнбал Пүрэвсүрэн", "x".repeat(101)))))
                .andExpect(status().isBadRequest());
        mvc.perform(put(path(workspaceId) + "/" + id).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new Request("ADMIN", "Захиргаа", "", true, null, "Цэдэнбал Пүрэвсүрэн", "  "))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.managerTitle").value("Хэлтсийн удирдлага"))
                .andExpect(jsonPath("$.data.managerName").value("Цэдэнбал Пүрэвсүрэн"));
    }

    @Test
    void manualManagerNameCanBeCreatedChangedListedAndClearedWithoutAnAccount() throws Exception {
        Long workspaceId = workspace("ORGANIZATION");
        var auth = auth(member(workspaceId, Role.DIRECTOR, "ORG_MEMBER"), Role.DIRECTOR);
        var mvc = mvc();
        var result = mvc.perform(post(path(workspaceId)).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new Request("HR", "Human Resources", "", true, null, "  Бат Болд  "))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.managerName").value("Бат Болд"))
                .andExpect(jsonPath("$.data.managerUserId").isEmpty()).andReturn();
        long id = json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
        assertEquals("Бат Болд", jdbc.queryForObject("SELECT manager_name FROM org_departments WHERE id=?", String.class, id));
        mvc.perform(put(path(workspaceId) + "/" + id).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new Request("HR", "Human Resources", "", true, null, "Саруул"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.managerName").value("Саруул"));
        mvc.perform(get(path(workspaceId)).with(auth)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].managerName").value("Саруул"));
        mvc.perform(put(path(workspaceId) + "/" + id).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new Request("HR", "Human Resources", "", true, null, "x".repeat(151)))))
                .andExpect(status().isBadRequest());
        mvc.perform(put(path(workspaceId) + "/" + id).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new Request("HR", "Human Resources", "", true, null, "  "))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.managerName").isEmpty());
        assertNull(jdbc.queryForObject("SELECT manager_name FROM org_departments WHERE id=?", String.class, id));
    }

    @Test
    void managerSelectionIsSavedListedChangedAndCleared() throws Exception {
        Long workspaceId = workspace("ORGANIZATION");
        var auth = auth(member(workspaceId, Role.DIRECTOR, "ORG_MEMBER"), Role.DIRECTOR);
        Long firstManager = member(workspaceId, Role.MEMBER, "ORG_MEMBER");
        Long secondManager = member(workspaceId, Role.MEMBER, "ORG_MEMBER");
        jdbc.update("UPDATE users SET full_name=? WHERE id=?", "Department Manager", firstManager);
        var mvc = mvc();
        var result = mvc.perform(post(path(workspaceId)).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new Request("HR", "Human Resources", "", true, firstManager))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.managerUserId").value(firstManager))
                .andExpect(jsonPath("$.data.managerName").value("Department Manager")).andReturn();
        long id = json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
        mvc.perform(get(path(workspaceId)).with(auth)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].managerUserId").value(firstManager));
        mvc.perform(put(path(workspaceId) + "/" + id).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new Request("HR", "Human Resources", "", true, secondManager))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.managerUserId").value(secondManager));
        mvc.perform(put(path(workspaceId) + "/" + id).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(body("HR", "Human Resources", true))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.managerUserId").isEmpty());
        assertNull(jdbc.queryForObject("SELECT manager_user_id FROM org_departments WHERE id=?", Long.class, id));
    }

    @Test
    void unrelatedInactiveExpiredAndRemovedUsersCannotBeDepartmentManagers() throws Exception {
        Long workspaceId = workspace("ORGANIZATION");
        var auth = auth(member(workspaceId, Role.DIRECTOR, "ORG_MEMBER"), Role.DIRECTOR);
        Long unrelated = member(workspace("ORGANIZATION"), Role.MEMBER, "ORG_MEMBER");
        Long inactive = member(workspaceId, Role.MEMBER, "ORG_MEMBER");
        Long expired = member(workspaceId, Role.MEMBER, "ORG_MEMBER");
        Long removed = member(workspaceId, Role.MEMBER, "ORG_MEMBER");
        jdbc.update("UPDATE users SET is_active=FALSE WHERE id=?", inactive);
        jdbc.update("UPDATE iam_memberships SET expires_at=? WHERE user_id=?", java.time.LocalDate.now().minusDays(1), expired);
        jdbc.update("UPDATE iam_memberships SET status='REMOVED' WHERE user_id=?", removed);
        var mvc = mvc();
        for (Long managerId : List.of(unrelated, inactive, expired, removed)) {
            mvc.perform(post(path(workspaceId)).with(auth).contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(new Request("HR", "Human Resources", "", true, managerId))))
                    .andExpect(status().isBadRequest());
        }
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM org_departments WHERE tenant_id=?", Integer.class, workspaceId));
        var result = mvc.perform(post(path(workspaceId)).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(body("HR", "Human Resources", true))).andExpect(status().isOk()).andReturn();
        long id = json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
        mvc.perform(put(path(workspaceId) + "/" + id).with(auth).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new Request("HR", "Changed name", "", true, unrelated))))
                .andExpect(status().isBadRequest());
        assertEquals("Human Resources", jdbc.queryForObject("SELECT name FROM org_departments WHERE id=?", String.class, id));
    }
}
