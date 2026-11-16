package com.backend.security;

import com.backend.dto.JobDtos;
import com.backend.dto.RequestDtos;
import com.backend.entity.User;
import com.backend.enums.Role;
import com.backend.exception.ApiException;
import com.backend.repository.UserRepository;
import com.backend.service.JobService;
import com.backend.service.RequestService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class WorkManagementTest {
    @Autowired JobService jobs;
    @Autowired RequestService requests;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;
    @Autowired org.springframework.web.context.WebApplicationContext context;

    private org.springframework.test.web.servlet.MockMvc mvc() {
        return org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(context)
                .apply(org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity()).build();
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor authenticated(Long id, Role role) {
        return org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(id, null,
                        java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_" + role))));
    }

    private Long member(Long tenantId, Role role) {
        User user = users.save(User.builder().username(UUID.randomUUID().toString()).fullName("Test assignee")
                .passwordHash("unused").role(role).build());
        jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status) VALUES(?,?,?,'ACTIVE')",
                user.getId(), tenantId, "ORG_MEMBER");
        jdbc.update("UPDATE iam_memberships SET work_role=? WHERE user_id=? AND tenant_id=?", role.name(), user.getId(), tenantId);
        return user.getId();
    }

    @AfterEach
    void clearTenant() { TenantContextHolder.clear(); }

    private Long tenant() {
        String key = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO ten_tenants(public_id,name,slug,type,logo_url) VALUES(?,?,?,'ORGANIZATION',?)",
                key, "Test organization", key, "test.png");
        return jdbc.queryForObject("SELECT id FROM ten_tenants WHERE public_id=?", Long.class, key);
    }

    private Long user() {
        return users.save(User.builder().username(UUID.randomUUID().toString())
                .passwordHash("unused").role(Role.WORKER).build()).getId();
    }

    private JobDtos.Res createJob(Long actor) {
        return jobs.create(JobDtos.CreateReq.builder().title("Test job").build(), actor);
    }

    @Test
    void jobsAndRequestsCanBeCreatedInTwoTenantsWithoutCodeCollisions() {
        Long actor = user();
        Long firstTenant = tenant();
        Long secondTenant = tenant();
        TenantContextHolder.setTenantId(firstTenant);
        var firstJob = createJob(actor);
        var firstRequest = requests.create(RequestDtos.CreateReq.builder().title("First request").build(), actor);
        TenantContextHolder.setTenantId(secondTenant);
        var secondJob = createJob(actor);
        var secondRequest = requests.create(RequestDtos.CreateReq.builder().title("Second request").build(), actor);
        assertNotEquals(firstJob.getJobCode(), secondJob.getJobCode());
        assertNotEquals(firstRequest.getRequestCode(), secondRequest.getRequestCode());
        assertEquals(404, assertThrows(ApiException.class, () -> jobs.byId(firstJob.getId())).getStatus());
        assertEquals(404, assertThrows(ApiException.class, () -> requests.byId(firstRequest.getId())).getStatus());
        assertEquals(secondJob.getId(), jobs.all().getFirst().getId());
    }

    @Test
    void statusRequiresAcceptanceAndAssigneeAndConfirmedJobsCannotChange() {
        Long actor = user();
        Long other = user();
        TenantContextHolder.setTenantId(tenant());
        var job = createJob(actor);
        var progress = JobDtos.UpdateStatusReq.builder().status("IN_PROGRESS").build();
        assertThrows(ApiException.class, () -> jobs.changeStatus(job.getId(), progress, actor));
        jobs.accept(job.getId(), actor);
        assertEquals(403, assertThrows(ApiException.class,
                () -> jobs.changeStatus(job.getId(), progress, other)).getStatus());
        assertEquals("IN_PROGRESS", jobs.changeStatus(job.getId(), progress, actor).getStatus());
        jobs.changeStatus(job.getId(), JobDtos.UpdateStatusReq.builder().status("COMPLETED").build(), actor);
        jobs.confirm(job.getId(), actor);
        assertEquals(409, assertThrows(ApiException.class,
                () -> jobs.changeStatus(job.getId(), progress, actor)).getStatus());
    }

    @Test
    void acceptedRequestKeepsJobLinkAndCannotBeRejected() {
        Long actor = user();
        TenantContextHolder.setTenantId(tenant());
        var request = requests.create(RequestDtos.CreateReq.builder().title("Request").build(), actor);
        requests.accept(request.getId(), actor);
        assertTrue(jobs.all().stream().anyMatch(job -> request.getId().equals(job.getRequestId())));
        assertEquals(409, assertThrows(ApiException.class, () -> requests.reject(request.getId(), actor)).getStatus());
    }

    @Test
    void directorOnlySeesAndAssignsActiveMembersOfSelectedWorkspace() throws Exception {
        Long tenantId = tenant();
        Long director = member(tenantId, Role.DIRECTOR);
        Long ownMember = member(tenantId, Role.MEMBER);
        Long otherMember = member(tenant(), Role.MEMBER);
        Long expired = member(tenantId, Role.MEMBER);
        jdbc.update("UPDATE iam_memberships SET expires_at=? WHERE user_id=?",
                java.time.LocalDate.now().minusDays(1), expired);
        var mvc = mvc();
        var auth = authenticated(director, Role.DIRECTOR);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/jobs/assignees")
                .with(auth).header("X-Workspace-ID", tenantId))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.data.length()").value(2))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.data[*].userId",
                        org.hamcrest.Matchers.hasItems(director.intValue(), ownMember.intValue())));
        TenantContextHolder.setTenantId(tenantId);
        var job = createJob(director);
        assertEquals(ownMember, jobs.assign(job.getId(), ownMember).getAssignedToId());
        assertEquals(404, assertThrows(ApiException.class, () -> jobs.assign(job.getId(), otherMember)).getStatus());
        assertEquals(404, assertThrows(ApiException.class, () -> jobs.assign(job.getId(), expired)).getStatus());
        assertEquals(ownMember, jobs.byId(job.getId()).getAssignedToId());
    }

    @Test
    void memberCanSeeAcceptAndCompleteJobAssignedByDirectorThroughApi() throws Exception {
        Long tenantId = tenant();
        Long director = member(tenantId, Role.DIRECTOR);
        Long target = member(tenantId, Role.MEMBER);
        var mvc = mvc();
        var managerAuth = authenticated(director, Role.DIRECTOR);
        var memberAuth = authenticated(target, Role.MEMBER);
        var result = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/jobs")
                .with(managerAuth).header("X-Workspace-ID", tenantId).contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Assigned job\",\"assignedTo\":" + target + "}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.data.assignedToId").value(target))
                .andReturn();
        long jobId = context.getBean(com.fasterxml.jackson.databind.ObjectMapper.class)
                .readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/jobs/my")
                .with(memberAuth).header("X-Workspace-ID", tenantId))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.data[0].id").value(jobId));
        String path = "/api/v1/jobs/" + jobId;
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(path + "/status")
                .with(memberAuth).header("X-Workspace-ID", tenantId).contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isConflict());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(path + "/accept")
                .with(memberAuth).header("X-Workspace-ID", tenantId))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(path + "/status")
                .with(managerAuth).header("X-Workspace-ID", tenantId).contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(path + "/status")
                .with(memberAuth).header("X-Workspace-ID", tenantId).contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.data.status").value("DONE"));
    }

    @Test
    void cancellationPreservesTheJobRecordsReasonAndNotifiesAssignee() throws Exception {
        Long tenantId = tenant();
        Long director = member(tenantId, Role.DIRECTOR);
        Long worker = member(tenantId, Role.WORKER);
        TenantContextHolder.setTenantId(tenantId);
        var job = jobs.create(JobDtos.CreateReq.builder().title("Duplicate work").assignedTo(worker).build(), director);
        var mvc = mvc();
        String path = "/api/v1/jobs/" + job.getId() + "/cancel";
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(path)
                .with(authenticated(worker, Role.DIRECTOR)).header("X-Workspace-ID", tenantId)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"reason\":\"Duplicate\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(path)
                .with(authenticated(director, Role.DIRECTOR)).header("X-Workspace-ID", tenantId)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"reason\":\"  Duplicate work  \"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.data.status").value("CANCELLED"));
        assertEquals("CANCELLED", jdbc.queryForObject("SELECT status FROM jobs WHERE id=?", String.class, job.getId()));
        assertEquals("Duplicate work", jdbc.queryForObject("SELECT comment FROM activity_logs WHERE job_id=? AND action='CANCELLED'", String.class, job.getId()));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM app_notifications WHERE resource_id=? AND kind='JOB_CANCELLED' AND user_id=?", Integer.class, job.getId(), worker));
        TenantContextHolder.setTenantId(tenantId);
        assertEquals(409, assertThrows(ApiException.class, () -> jobs.cancel(job.getId(), director, "Again")).getStatus());
        assertEquals(409, assertThrows(ApiException.class, () -> jobs.accept(job.getId(), worker)).getStatus());
        assertEquals(409, assertThrows(ApiException.class, () -> jobs.assign(job.getId(), worker)).getStatus());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM activity_logs WHERE job_id=? AND action='CANCELLED'", Integer.class, job.getId()));
    }

    @Test
    void cancellationIsScopedValidatedAndTerminalForAcceptedWork() {
        Long tenantId = tenant();
        Long director = member(tenantId, Role.DIRECTOR), supporter = member(tenantId, Role.SUPPORTER), worker = member(tenantId, Role.WORKER);
        Long otherTenant = tenant();
        Long foreignDirector = member(otherTenant, Role.DIRECTOR);
        TenantContextHolder.setTenantId(tenantId);
        var job = jobs.create(JobDtos.CreateReq.builder().title("Accepted work").assignedTo(worker).build(), director);
        jobs.accept(job.getId(), worker);
        var cancelStatus = JobDtos.UpdateStatusReq.builder().status("CANCELLED").note("Stop work").build();
        assertEquals(403, assertThrows(ApiException.class, () -> jobs.changeStatus(job.getId(), cancelStatus, worker)).getStatus());
        assertEquals(400, assertThrows(ApiException.class, () -> jobs.cancel(job.getId(), director, " ")).getStatus());
        assertEquals(400, assertThrows(ApiException.class, () -> jobs.cancel(job.getId(), director, "x".repeat(1001))).getStatus());
        TenantContextHolder.setTenantId(otherTenant);
        assertEquals(404, assertThrows(ApiException.class, () -> jobs.cancel(job.getId(), foreignDirector, "Stop work")).getStatus());
        TenantContextHolder.setTenantId(tenantId);
        assertEquals("CANCELLED", jobs.changeStatus(job.getId(), cancelStatus, supporter).getStatus());
        assertEquals(409, assertThrows(ApiException.class, () -> jobs.changeStatus(job.getId(), JobDtos.UpdateStatusReq.builder().status("IN_PROGRESS").build(), worker)).getStatus());
        var done = jobs.create(JobDtos.CreateReq.builder().title("Completed work").assignedTo(worker).build(), director);
        jobs.accept(done.getId(), worker);
        jobs.changeStatus(done.getId(), JobDtos.UpdateStatusReq.builder().status("DONE").build(), worker);
        assertEquals(409, assertThrows(ApiException.class, () -> jobs.cancel(done.getId(), director, "Stop work")).getStatus());
        jobs.confirm(done.getId(), director);
        assertEquals(409, assertThrows(ApiException.class, () -> jobs.cancel(done.getId(), director, "Stop work")).getStatus());
    }
}
