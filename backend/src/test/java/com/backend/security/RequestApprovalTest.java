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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.context.WebApplicationContext;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

@SpringBootTest
class RequestApprovalTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired RequestService requests;
    @Autowired JobService jobs;
    @Autowired WebApplicationContext context;
    @AfterEach void clear() { TenantContextHolder.clear(); }
    private Long tenant() {
        String key=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO ten_tenants(public_id,name,slug,type,logo_url) VALUES(?,?,?,'ORGANIZATION','test.png')",key,key,key);
        return jdbc.queryForObject("SELECT id FROM ten_tenants WHERE public_id=?",Long.class,key);
    }
    private User member(Long tenant,Role role) {
        User user=users.save(User.builder().username(UUID.randomUUID().toString()).passwordHash("unused").role(role).build());
        jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status,work_role) VALUES(?,?,'ORG_MEMBER','ACTIVE',?)",user.getId(),tenant,role.name());
        return user;
    }
    private Long request(Long tenant,User creator) {
        TenantContextHolder.setTenantId(tenant);
        return requests.create(RequestDtos.CreateReq.builder().title("Atomic approval").build(),creator.getId()).getId();
    }
    private RequestDtos.AcceptReq assignment(User assignee) { return RequestDtos.AcceptReq.builder().assignedTo(assignee.getId()).dueDate(LocalDate.now().plusDays(2)).build(); }

    @Test void oneHttpApprovalCommitsRequestAssignmentDeadlineAndNotificationTogether() throws Exception {
        Long tenant=tenant(); User director=member(tenant,Role.DIRECTOR), worker=member(tenant,Role.WORKER);
        Long request=request(tenant,director);
        var auth=authentication(new UsernamePasswordAuthenticationToken(director.getId(),null,List.of(new SimpleGrantedAuthority("ROLE_DIRECTOR"))));
        webAppContextSetup(context).apply(springSecurity()).build().perform(patch("/api/v1/requests/"+request+"/accept").with(auth)
                .header("X-Workspace-ID",tenant).contentType("application/json").content("{\"assignedTo\":"+worker.getId()+",\"jobDescription\":\"Approval details\",\"dueDate\":\""+LocalDate.now().plusDays(2)+"\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.data.linkedJob.assignedToId").value(worker.getId()))
                .andExpect(jsonPath("$.data.linkedJob.description").value("Approval details"))
                .andExpect(jsonPath("$.data.linkedJob.dueDate").value(LocalDate.now().plusDays(2).toString()));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM jobs WHERE tenant_id=? AND request_id=? AND assigned_to=?",Integer.class,tenant,request,worker.getId()));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM app_notifications WHERE tenant_id=? AND user_id=? AND kind='JOB_ASSIGNED'",Integer.class,tenant,worker.getId()));
    }

    @Test void invalidForeignOrExpiredAssigneesLeaveTheRequestNewAndCreateNoJob() {
        Long tenant=tenant(); User director=member(tenant,Role.DIRECTOR), foreign=member(tenant(),Role.WORKER), expired=member(tenant,Role.WORKER);
        Long request=request(tenant,director);
        jdbc.update("UPDATE iam_memberships SET expires_at=? WHERE user_id=?",LocalDate.now().minusDays(1),expired.getId());
        for (User target:List.of(foreign,expired)) {
            assertEquals(404,assertThrows(ApiException.class,()->requests.accept(request,director.getId(),assignment(target))).getStatus());
            assertEquals("NEW",requests.byId(request).getStatus());
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM jobs WHERE request_id=?",Integer.class,request));
        }
    }

    @Test void existingLegacyLinkedJobIsReusedAndAssignedWithoutCreatingAnother() {
        Long tenant=tenant(); User director=member(tenant,Role.DIRECTOR), worker=member(tenant,Role.WORKER);
        Long request=request(tenant,director);
        var existing=jobs.create(JobDtos.CreateReq.builder().title("Existing").requestId(request).build(),director.getId());
        var approved=requests.accept(request,director.getId(),assignment(worker));
        assertEquals(existing.getId(),approved.getLinkedJob().getId());
        assertEquals(worker.getId(),approved.getLinkedJob().getAssignedToId());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM jobs WHERE request_id=?",Integer.class,request));
    }

    @Test void concurrentAssignedApprovalsCommitExactlyOneJob() throws Exception {
        Long tenant=tenant(); User director=member(tenant,Role.DIRECTOR), worker=member(tenant,Role.WORKER);
        Long request=request(tenant,director);
        var start=new CountDownLatch(1); var executor=Executors.newFixedThreadPool(2);
        Callable<Integer> action=()->{ TenantContextHolder.setTenantId(tenant); try { start.await(); requests.accept(request,director.getId(),assignment(worker)); return 200; }
            catch(ApiException e) { return e.getStatus(); } finally { TenantContextHolder.clear(); } };
        try {
            var first=executor.submit(action); var second=executor.submit(action); start.countDown();
            assertEquals(List.of(200,409),java.util.stream.Stream.of(first.get(10,TimeUnit.SECONDS),second.get(10,TimeUnit.SECONDS)).sorted().toList());
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM jobs WHERE request_id=? AND assigned_to=?",Integer.class,request,worker.getId()));
        } finally { executor.shutdownNow(); }
    }

    @Test void approvalRacingWithRejectionCannotLeaveAJobForARejectedRequest() throws Exception {
        Long tenant=tenant(); User director=member(tenant,Role.DIRECTOR), worker=member(tenant,Role.WORKER);
        Long request=request(tenant,director);
        var start=new CountDownLatch(1); var executor=Executors.newFixedThreadPool(2);
        java.util.function.Function<Boolean,Integer> decide=approve->{
            TenantContextHolder.setTenantId(tenant);
            try {
                start.await();
                if (approve) requests.accept(request,director.getId(),assignment(worker));
                else requests.reject(request,director.getId());
                return 200;
            } catch(ApiException e) { return e.getStatus(); }
            catch(InterruptedException e) { Thread.currentThread().interrupt(); throw new RuntimeException(e); }
            finally { TenantContextHolder.clear(); }
        };
        try {
            var approve=executor.submit(()->decide.apply(true)); var reject=executor.submit(()->decide.apply(false)); start.countDown();
            assertEquals(List.of(200,409),java.util.stream.Stream.of(approve.get(10,TimeUnit.SECONDS),reject.get(10,TimeUnit.SECONDS)).sorted().toList());
            String status=jdbc.queryForObject("SELECT status FROM requests WHERE id=?",String.class,request);
            assertEquals("ACCEPTED".equals(status)?1:0,jdbc.queryForObject("SELECT COUNT(*) FROM jobs WHERE request_id=?",Integer.class,request));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM app_notifications WHERE tenant_id=? AND resource_id=? AND kind='REQUEST_DECIDED'",Integer.class,tenant,request));
        } finally { executor.shutdownNow(); }
    }
}
