package com.backend.service;

import com.backend.entity.User;
import com.backend.enums.Role;
import com.backend.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.context.WebApplicationContext;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

@SpringBootTest
class MemberLeadershipTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired ModuleCatalogService modules;
    @Autowired ObjectMapper json;
    @Autowired WebApplicationContext context;
    private Long workspace(String type) {
        String key=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO ten_tenants(public_id,name,slug,type,logo_url) VALUES(?,?,?,?,'test.png')",key,key,key,type);
        Long id=jdbc.queryForObject("SELECT id FROM ten_tenants WHERE public_id=?",Long.class,key);
        modules.enableSelectedModules(id,List.of("MEMBERS"));
        return id;
    }
    private User member(Long workspace,String membership,String workRole) {
        String key=UUID.randomUUID().toString();
        User user=users.save(User.builder().username(key).email(key+"@example.test").passwordHash("unused").role(Role.WORKER).build());
        jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status,work_role) VALUES(?,?,?,'ACTIVE',?)",user.getId(),workspace,membership,workRole);
        return user;
    }
    private RequestPostProcessor auth(User user) {
        return authentication(new UsernamePasswordAuthenticationToken(user.getId(),null,List.of(new SimpleGrantedAuthority("ROLE_WORKER"))));
    }
    private MockMvc mvc() { return webAppContextSetup(context).apply(springSecurity()).build(); }
    private String path(Long id) { return "/api/v1/workspaces/"+id+"/members"; }

    @Test void organizationAndClubOwnersAdminsAndDirectorsCanManageTheirMembersWithoutDepartmentService() throws Exception {
        var mvc=mvc();
        for (String type:List.of("ORGANIZATION","CLUB")) {
            String prefix=type.equals("CLUB")?"CLUB":"ORG";
            for (String membership:List.of(prefix+"_OWNER",prefix+"_ADMIN",prefix+"_MEMBER")) {
                Long workspace=workspace(type);
                User manager=member(workspace,membership,membership.endsWith("_MEMBER")?"DIRECTOR":"WORKER");
                String key=UUID.randomUUID().toString(), email=key+"@example.test";
                var response=mvc.perform(post(path(workspace)+"/new").with(auth(manager)).contentType("application/json")
                        .content(json.writeValueAsString(Map.of("fullName","Managed member","email",email,"username",key,"phone","99112233","password","new-password-123","platformRole","WORKER"))))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.data.role").value(prefix+"_MEMBER")).andReturn();
                Long id=json.readTree(response.getResponse().getContentAsString()).path("data").path("userId").asLong();
                mvc.perform(get(path(workspace)+"/profiles").with(auth(manager))).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(2));
                mvc.perform(put(path(workspace)+"/"+id+"/profile").with(auth(manager)).contentType("application/json")
                        .content(json.writeValueAsString(Map.of("username",key,"fullName","Updated member","email",email,"phone","99112233","role","SUPPORTER","isActive",true,"position","Coordinator"))))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.data.role").value("SUPPORTER")).andExpect(jsonPath("$.data.position").value("Coordinator"));
                assertEquals("SUPPORTER",jdbc.queryForObject("SELECT work_role FROM iam_memberships WHERE user_id=? AND tenant_id=?",String.class,id,workspace));
                mvc.perform(delete(path(workspace)+"/"+id).with(auth(manager))).andExpect(status().isOk());
                assertEquals("REMOVED",jdbc.queryForObject("SELECT status FROM iam_memberships WHERE user_id=? AND tenant_id=?",String.class,id,workspace));
                mvc.perform(get(path(workspace)+"/profiles").with(auth(manager))).andExpect(jsonPath("$.data.length()").value(1));
            }
        }
    }

    @Test void ordinaryExpiredInactiveAndForeignLeadersCannotUseMemberManagement() throws Exception {
        var mvc=mvc();
        for (String type:List.of("ORGANIZATION","CLUB")) {
            String prefix=type.equals("CLUB")?"CLUB":"ORG";
            Long workspace=workspace(type), foreign=workspace(type);
            User ordinary=member(workspace,prefix+"_MEMBER","WORKER");
            User manager=member(workspace,prefix+"_ADMIN","WORKER");
            mvc.perform(get(path(workspace)+"/profiles").with(auth(ordinary))).andExpect(status().isForbidden());
            mvc.perform(get(path(foreign)+"/profiles").with(auth(manager)).header("X-Workspace-ID",workspace)).andExpect(status().isForbidden());
            jdbc.update("UPDATE iam_memberships SET expires_at=? WHERE user_id=? AND tenant_id=?",LocalDate.now().minusDays(1),manager.getId(),workspace);
            mvc.perform(get(path(workspace)+"/profiles").with(auth(manager))).andExpect(status().isForbidden());
            jdbc.update("UPDATE iam_memberships SET expires_at=NULL,status='INACTIVE' WHERE user_id=? AND tenant_id=?",manager.getId(),workspace);
            mvc.perform(get(path(workspace)+"/profiles").with(auth(manager))).andExpect(status().isForbidden());
        }
    }

    @Test void disabledMemberServiceStillBlocksLeadershipManagement() throws Exception {
        var mvc=mvc();
        for (String type:List.of("ORGANIZATION","CLUB")) {
            Long workspace=workspace(type);
            User leader=member(workspace,type.equals("CLUB")?"CLUB_OWNER":"ORG_OWNER","WORKER");
            jdbc.update("UPDATE mod_tenant_modules SET status='DISABLED' WHERE tenant_id=? AND module_id IN (SELECT id FROM mod_modules WHERE code='MEMBERS')",workspace);
            mvc.perform(get(path(workspace)+"/profiles").with(auth(leader))).andExpect(status().isForbidden());
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM iam_memberships WHERE tenant_id=?",Integer.class,workspace));
        }
    }
}
