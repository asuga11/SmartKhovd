package com.backend.security;

import com.backend.dto.*;
import com.backend.entity.*;
import com.backend.enums.*;
import com.backend.exception.ApiException;
import com.backend.repository.*;
import com.backend.service.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class ProjectRegressionTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired AuthTokenRepository tokens;
    @Autowired JobRepository jobRepository;
    @Autowired ActivityLogRepository logRepository;
    @Autowired PasswordEncoder encoder;
    @Autowired AuthService auth;
    @Autowired UserService userService;
    @Autowired TokenCleanupService cleanup;
    @Autowired DepartmentService departments;
    @Autowired JobService jobs;
    @Autowired RequestService requests;
    @Autowired ActivityLogService logs;
    @Autowired InvitationService invitations;
    @Autowired WorkspaceService workspaces;
    @Autowired WebApplicationContext context;

    @AfterEach void clear() { TenantContextHolder.clear(); }

    private Long tenant() {
        String key = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO ten_tenants(public_id,name,slug,type,logo_url) VALUES(?,?,?,'ORGANIZATION','test.png')", key, "Regression test", key);
        return jdbc.queryForObject("SELECT id FROM ten_tenants WHERE public_id=?", Long.class, key);
    }

    private User user(Role role) {
        String key = UUID.randomUUID().toString();
        return users.save(User.builder().username(key).email(key + "@example.com").fullName("Full profile name").phone("99112233")
                .passwordHash(encoder.encode("correct-password")).role(role).build());
    }

    private void member(User user, Long tenantId, String role) {
        jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status) VALUES(?,?,?,'ACTIVE')", user.getId(), tenantId, role);
        jdbc.update("UPDATE iam_memberships SET work_role=? WHERE user_id=? AND tenant_id=?", user.getRole() == Role.ADMIN ? "MEMBER" : user.getRole().name(), user.getId(), tenantId);
    }

    @Test void expiredAccountLockStartsNewAttemptWindow() {
        User user = user(Role.WORKER);
        user.setFailedAttempts(5); user.setLockedUntil(LocalDateTime.now().minusMinutes(1)); users.save(user);
        assertThrows(ApiException.class, () -> auth.login(new AuthDtos.LoginReq(user.getUsername(), "wrong"), "127.0.0.1", "test"));
        User saved = users.findById(user.getId()).orElseThrow();
        assertEquals(1, saved.getFailedAttempts()); assertNull(saved.getLockedUntil());
    }

    @Test void meReturnsCurrentProfileWithoutSessionIdentifiers() throws Exception {
        User user = user(Role.WORKER);
        var login = auth.login(new AuthDtos.LoginReq(user.getUsername(), "correct-password"), "127.0.0.1", "test");
        var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + login.getAccessToken()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.fullName").value("Full profile name"))
                .andExpect(jsonPath("$.data.phone").value("99112233")).andExpect(jsonPath("$.data.jti").doesNotExist());
    }

    @Test void oldLoginAttemptsAreCleanedAndUnicodePasswordsRespectBcryptLimit() {
        var old = tokens.save(AuthToken.builder().tokenType(TokenType.LOGIN_ATTEMPT).issuedAt(LocalDateTime.now().minusDays(9)).build());
        var recent = tokens.save(AuthToken.builder().tokenType(TokenType.LOGIN_ATTEMPT).build());
        cleanup.cleanup();
        assertFalse(tokens.existsById(old.getId())); assertTrue(tokens.existsById(recent.getId()));
        assertEquals(400, assertThrows(ApiException.class, () -> auth.register(new AuthDtos.RegisterReq("Name", UUID.randomUUID() + "@example.com", "я".repeat(40)), "127.0.0.1", "test")).getStatus());
    }

    @Test void commentsSurviveReloadWithoutCrossTenantLeakage() {
        TenantContextHolder.setTenantId(tenant());
        User actor = user(Role.SUPPORTER);
        var request = requests.create(RequestDtos.CreateReq.builder().title("Commented request").build(), actor.getId());
        requests.comment(request.getId(), "Saved comment", actor.getId());
        assertEquals(List.of("Saved comment"), requests.byId(request.getId()).getComments());
        TenantContextHolder.setTenantId(tenant());
        assertTrue(logs.requestComments(request.getId()).isEmpty());
    }

    @Test void categoryUniquenessIsTenantScopedAndReferencedCategoriesCannotBeDeleted() {
        Long first = tenant(); Long second = tenant();
        var body = DepartmentDtos.Req.builder().code("HR").name("Human Resources").build();
        TenantContextHolder.setTenantId(first);
        var category = departments.create(body);
        assertEquals(409, assertThrows(ApiException.class, () -> departments.create(body)).getStatus());
        jobs.create(JobDtos.CreateReq.builder().title("Category job").departmentId(category.getId()).build(), user(Role.DIRECTOR).getId());
        assertEquals(409, assertThrows(ApiException.class, () -> departments.delete(category.getId())).getStatus());
        assertNotNull(departments.byId(category.getId()));
        TenantContextHolder.setTenantId(second); assertNotNull(departments.create(body));
    }

    @Test void cancelledJobsAndDuplicateRequestJobsAreRejected() {
        Long tenantId = tenant(); TenantContextHolder.setTenantId(tenantId);
        User actor = user(Role.DIRECTOR);
        var job = jobs.create(JobDtos.CreateReq.builder().title("Cancelled job").build(), actor.getId());
        var entity = jobRepository.findById(job.getId()).orElseThrow(); entity.setStatus(JobStatus.CANCELLED); jobRepository.save(entity);
        assertEquals(409, assertThrows(ApiException.class, () -> jobs.accept(job.getId(), actor.getId())).getStatus());
        assertEquals(409, assertThrows(ApiException.class, () -> jobs.assign(job.getId(), actor.getId())).getStatus());
        var request = requests.create(RequestDtos.CreateReq.builder().title("Request").build(), actor.getId());
        var body = JobDtos.CreateReq.builder().title("Linked job").requestId(request.getId()).build();
        jobs.create(body, actor.getId());
        assertEquals(409, assertThrows(ApiException.class, () -> jobs.create(body, actor.getId())).getStatus());
        requests.accept(request.getId(), actor.getId());
        assertEquals(1, jobs.all().stream().filter(j -> request.getId().equals(j.getRequestId())).count());
    }

    @Test void concurrentApprovalsCreateOnlyOneLinkedJob() throws Exception {
        Long tenantId = tenant(); TenantContextHolder.setTenantId(tenantId);
        Long actor = user(Role.DIRECTOR).getId();
        var request = requests.create(RequestDtos.CreateReq.builder().title("Concurrent request").build(), actor);
        var executor = Executors.newFixedThreadPool(2); var start = new CountDownLatch(1);
        Callable<Integer> approve = () -> {
            TenantContextHolder.setTenantId(tenantId);
            try { start.await(); requests.accept(request.getId(), actor); return 200; }
            catch (ApiException e) { return e.getStatus(); }
            finally { TenantContextHolder.clear(); }
        };
        try {
            var first = executor.submit(approve); var second = executor.submit(approve); start.countDown();
            var results = List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertEquals(1, results.stream().filter(s -> s == 200).count());
            assertEquals(1, results.stream().filter(s -> s == 409).count()); assertEquals(1, jobs.all().size());
        } finally { executor.shutdownNow(); }
    }

    @Test void adminUserAuditIsSavedWithoutCredentialsAndPasswordChangeRevokesSessions() {
        Long tenantId = tenant(); TenantContextHolder.setTenantId(tenantId);
        User admin = user(Role.ADMIN);
        var created = userService.create(UserDtos.CreateReq.builder().username(UUID.randomUUID().toString()).email(UUID.randomUUID() + "@example.com")
                .fullName("Audited user").password("initial-password").role("WORKER").workspaceIds(List.of(tenantId)).build(), admin.getId());
        var events = logs.auditByUser(created.getId()); assertEquals(1, events.size());
        var stored = logRepository.findByLogTypeAndTargetUserIdAndTenantIdOrderByCreatedAtDesc(LogType.USER_AUDIT, created.getId(), tenantId).getFirst();
        assertNotNull(stored.getNewData()); assertFalse(stored.getNewData().toLowerCase().contains("password"));
        var login = auth.login(new AuthDtos.LoginReq(created.getUsername(), "initial-password"), "127.0.0.1", "test");
        userService.update(created.getId(), UserDtos.UpdateReq.builder().password("changed-password").build(), admin.getId());
        String jti = context.getBean(JwtService.class).getJti(context.getBean(JwtService.class).parseAccess(login.getAccessToken()));
        assertNotNull(tokens.findByJti(jti).orElseThrow().getRevokedAt());
    }

    @Test void invitationsCannotCrossWorkspaceTypesOrOverwriteExistingOwners() {
        Long tenantId = tenant(); TenantContextHolder.setTenantId(tenantId);
        User owner = user(Role.MEMBER); User target = user(Role.MEMBER);
        member(owner, tenantId, "ORG_OWNER"); member(target, tenantId, "ORG_OWNER");
        assertEquals(400, assertThrows(ApiException.class, () -> invitations.create(owner.getId(), new ErpCoreDtos.CreateInvitationRequest(target.getEmail(), "CLUB_ADMIN"))).getStatus());
        var invitation = invitations.create(owner.getId(), new ErpCoreDtos.CreateInvitationRequest(target.getEmail(), "ORG_MEMBER"));
        assertEquals(409, assertThrows(ApiException.class, () -> invitations.accept(target.getId(), new ErpCoreDtos.AcceptInvitationRequest(invitation.token()))).getStatus());
        assertEquals("ORG_OWNER", jdbc.queryForObject("SELECT role FROM iam_memberships WHERE tenant_id=? AND user_id=?", String.class, tenantId, target.getId()));
    }

    @Test void longDuplicateWorkspaceSlugsStayWithinColumnLimit() {
        User actor = user(Role.ADMIN);
        String slug = "x".repeat(80);
        workspaces.createWithoutLogo(actor.getId(), new WorkspaceDtos.CreateWorkspaceRequest("First", "ORGANIZATION", slug, null));
        var second = workspaces.createWithoutLogo(actor.getId(), new WorkspaceDtos.CreateWorkspaceRequest("Second", "ORGANIZATION", slug, null));
        assertEquals(80, second.slug().length()); assertNotEquals(slug, second.slug());
    }

    @Test void joiningAnotherWorkspaceRequiresPlatformAdministration() throws Exception {
        Long target = tenant();
        User worker = user(Role.WORKER);
        User admin = user(Role.ADMIN);
        var workerLogin = auth.login(new AuthDtos.LoginReq(worker.getUsername(), "correct-password"), "127.0.0.1", "test");
        var adminLogin = auth.login(new AuthDtos.LoginReq(admin.getUsername(), "correct-password"), "127.0.0.1", "test");
        var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(post("/api/v1/workspaces/" + target + "/join").header("Authorization", "Bearer " + workerLogin.getAccessToken()))
                .andExpect(status().isForbidden());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM iam_memberships WHERE user_id=? AND tenant_id=?", Integer.class, worker.getId(), target));
        mvc.perform(post("/api/v1/workspaces/" + target + "/join").header("Authorization", "Bearer " + adminLogin.getAccessToken()))
                .andExpect(status().isForbidden());
    }

    @Test void malformedJsonAndInvalidParameterTypesReturn400() throws Exception {
        Long tenantId = tenant();
        User actor = user(Role.DIRECTOR); member(actor, tenantId, "ORG_MEMBER");
        String access = auth.login(new AuthDtos.LoginReq(actor.getUsername(), "correct-password"), "127.0.0.1", "test").getAccessToken();
        var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(post("/api/v1/jobs").header("Authorization", "Bearer " + access).header("X-Workspace-ID", tenantId)
                .contentType("application/json").content("{bad json")) .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/jobs/my?from=invalid").header("Authorization", "Bearer " + access).header("X-Workspace-ID", tenantId))
                .andExpect(status().isBadRequest());
    }
}
