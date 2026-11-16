package com.backend.security;

import com.backend.dto.JobDtos;
import com.backend.dto.RequestDtos;
import com.backend.entity.User;
import com.backend.enums.Role;
import com.backend.exception.ApiException;
import com.backend.repository.UserRepository;
import com.backend.service.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

@SpringBootTest
class SupportServicesTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired JobService jobs;
    @Autowired RequestService requests;
    @Autowired NotificationService notifications;
    @Autowired JobReminderService reminders;
    @Autowired ReportExportService exports;
    @Autowired PlatformTransactionManager transactions;
    @Autowired WebApplicationContext context;

    @AfterEach void clear() { TenantContextHolder.clear(); }
    private Long tenant() {
        String key=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO ten_tenants(public_id,name,slug,type,logo_url) VALUES(?,?,?,'ORGANIZATION','test.png')",key,key,key);
        return jdbc.queryForObject("SELECT id FROM ten_tenants WHERE public_id=?",Long.class,key);
    }
    private User member(Long tenant, Role role) {
        var user=users.save(User.builder().username(UUID.randomUUID().toString()).fullName("Service tester").passwordHash("unused").role(role).build());
        jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status,work_role) VALUES(?,?,'ORG_MEMBER','ACTIVE',?)",user.getId(),tenant,role.name());
        return user;
    }
    private RequestPostProcessor auth(User user) {
        return authentication(new UsernamePasswordAuthenticationToken(user.getId(),null,List.of(new SimpleGrantedAuthority("ROLE_"+user.getRole()))));
    }
    private JobDtos.Res job(Long tenant, User director, User worker, String title, LocalDate due) {
        TenantContextHolder.setTenantId(tenant);
        return jobs.create(JobDtos.CreateReq.builder().title(title).assignedTo(worker.getId()).dueDate(due).build(),director.getId());
    }
    private void disableFeature(Long tenant,String feature) {
        jdbc.update("INSERT INTO ten_settings(tenant_id,setting_key,setting_value) VALUES(?,'features.configured','true')",tenant);
        jdbc.update("INSERT INTO mod_tenant_modules(tenant_id,module_id,status) SELECT ?,id,'ENABLED' FROM mod_modules WHERE code IN ('CORE','JOBS','REQUESTS','REPORTS') AND code<>?",tenant,feature);
    }

    @Test void assignmentCompletionConfirmationAndRequestDecisionsReachTheRightInbox() {
        Long tenant=tenant(); var director=member(tenant,Role.DIRECTOR); var worker=member(tenant,Role.WORKER); var supporter=member(tenant,Role.SUPPORTER);
        var job=job(tenant,director,worker,"Assigned work",LocalDate.now());
        assertEquals("JOB_ASSIGNED",notifications.inbox(worker.getId(),null,30,false).items().getFirst().kind());
        jobs.accept(job.getId(),worker.getId());
        var done=new JobDtos.UpdateStatusReq(); done.setStatus("DONE");
        jobs.changeStatus(job.getId(),done,worker.getId());
        assertTrue(notifications.inbox(director.getId(),null,30,false).items().stream().anyMatch(n -> n.kind().equals("JOB_COMPLETED")));
        jobs.confirm(job.getId(),director.getId()); jobs.confirm(job.getId(),director.getId());
        assertEquals(1,notifications.inbox(worker.getId(),null,30,false).items().stream().filter(n -> n.kind().equals("JOB_CONFIRMED")).count());
        var request=requests.create(RequestDtos.CreateReq.builder().title("Service request").build(),supporter.getId());
        assertTrue(notifications.inbox(director.getId(),null,30,false).items().stream().anyMatch(n -> n.kind().equals("REQUEST_CREATED")));
        requests.reject(request.getId(),director.getId());
        assertEquals("REQUEST_DECIDED",notifications.inbox(supporter.getId(),null,30,false).items().getFirst().kind());
    }

    @Test void rolledBackWorkDoesNotLeaveAnAssignmentNotification() {
        Long tenant=tenant(); var director=member(tenant,Role.DIRECTOR); var worker=member(tenant,Role.WORKER);
        new TransactionTemplate(transactions).executeWithoutResult(tx -> { job(tenant,director,worker,"Rollback",LocalDate.now()); tx.setRollbackOnly(); });
        assertEquals(0,notifications.inbox(worker.getId(),null,30,false).unreadCount());
    }

    @Test void inboxReadStatePaginationAndPreferencesAreScopedToRecipientAndTenant() throws Exception {
        Long tenant=tenant(); var director=member(tenant,Role.DIRECTOR); var worker=member(tenant,Role.WORKER); var other=member(tenant,Role.WORKER);
        job(tenant,director,worker,"One",null); job(tenant,director,worker,"Two",null);
        var first=notifications.inbox(worker.getId(),null,1,false);
        assertEquals(2,first.unreadCount()); assertNotNull(first.nextCursor());
        var second=notifications.inbox(worker.getId(),first.nextCursor(),1,false);
        assertNotEquals(first.items().getFirst().id(),second.items().getFirst().id()); assertNull(second.nextCursor());
        Long notification=first.items().getFirst().id();
        assertEquals(404,assertThrows(ApiException.class,()->notifications.markRead(other.getId(),notification)).getStatus());
        notifications.markRead(worker.getId(),notification); notifications.markRead(worker.getId(),notification);
        assertEquals(1,notifications.inbox(worker.getId(),null,30,true).items().size());
        assertTrue(notifications.preferences(worker.getId()).remindersEnabled());
        notifications.updatePreferences(worker.getId(),false);
        assertFalse(notifications.preferences(worker.getId()).remindersEnabled());
        assertTrue(notifications.preferences(other.getId()).remindersEnabled());
        var mvc=webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(get("/api/v1/notifications").with(auth(other)).header("X-Workspace-ID",tenant)).andExpect(status().isOk()).andExpect(jsonPath("$.data.unreadCount").value(0));
        mvc.perform(patch("/api/v1/notifications/"+notification+"/read").with(auth(other)).header("X-Workspace-ID",tenant)).andExpect(status().isNotFound());
        Long foreign=tenant(); member(foreign,Role.DIRECTOR);
        TenantContextHolder.setTenantId(foreign);
        assertEquals(403,assertThrows(ApiException.class,()->notifications.inbox(worker.getId(),null,30,false)).getStatus());
        mvc.perform(get("/api/v1/notifications").with(auth(worker)).header("X-Workspace-ID",foreign)).andExpect(status().isForbidden());
    }

    @Test void reminderRunsAreIdempotentAndHonorCompletionExpiryPreferencesAndFeatureFlags() {
        Long tenant=tenant(); var director=member(tenant,Role.DIRECTOR); var worker=member(tenant,Role.WORKER);
        LocalDate today=LocalDate.now();
        var due=job(tenant,director,worker,"Due tomorrow",today.plusDays(1));
        var late=job(tenant,director,worker,"Overdue",today.minusDays(2));
        var finished=job(tenant,director,worker,"Finished",today.minusDays(1));
        job(tenant,director,worker,"Future",today.plusDays(10));
        jdbc.update("UPDATE jobs SET status='DONE' WHERE id=?",finished.getId());
        reminders.generate(today); reminders.generate(today);
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM app_notifications WHERE tenant_id=? AND kind IN ('JOB_DUE_SOON','JOB_OVERDUE')",Integer.class,tenant));
        reminders.generate(today.plusDays(1));
        assertEquals(4,jdbc.queryForObject("SELECT COUNT(*) FROM app_notifications WHERE tenant_id=? AND kind IN ('JOB_DUE_SOON','JOB_OVERDUE')",Integer.class,tenant));
        notifications.updatePreferences(worker.getId(),false); reminders.generate(today.plusDays(2));
        assertEquals(4,jdbc.queryForObject("SELECT COUNT(*) FROM app_notifications WHERE tenant_id=? AND kind IN ('JOB_DUE_SOON','JOB_OVERDUE')",Integer.class,tenant));
        notifications.updatePreferences(worker.getId(),true);
        jdbc.update("UPDATE iam_memberships SET expires_at=? WHERE user_id=? AND tenant_id=?",today.minusDays(1),worker.getId(),tenant);
        reminders.generate(today.plusDays(2));
        assertEquals(4,jdbc.queryForObject("SELECT COUNT(*) FROM app_notifications WHERE tenant_id=? AND kind IN ('JOB_DUE_SOON','JOB_OVERDUE')",Integer.class,tenant));
        jdbc.update("UPDATE iam_memberships SET expires_at=NULL WHERE user_id=? AND tenant_id=?",worker.getId(),tenant);
        disableFeature(tenant,"JOBS"); reminders.generate(today.plusDays(3));
        assertEquals(0,notifications.inbox(worker.getId(),null,30,false).items().size());
        assertEquals(4,jdbc.queryForObject("SELECT COUNT(*) FROM app_notifications WHERE tenant_id=? AND kind IN ('JOB_DUE_SOON','JOB_OVERDUE')",Integer.class,tenant));
    }

    @Test void csvExportEnforcesScopeDatesAndSourceFeaturesAndEscapesSpreadsheetFormulas() throws Exception {
        Long tenant=tenant(); var director=member(tenant,Role.DIRECTOR); var worker=member(tenant,Role.WORKER); var other=member(tenant,Role.WORKER);
        LocalDate today=LocalDate.now();
        job(tenant,director,worker,"=HYPERLINK(\"https://example.invalid\")",today);
        job(tenant,director,other,"Not worker data",today);
        Long foreign=tenant(); var foreignDirector=member(foreign,Role.DIRECTOR); var foreignWorker=member(foreign,Role.WORKER);
        job(foreign,foreignDirector,foreignWorker,"Foreign private work",today);
        TenantContextHolder.setTenantId(tenant);
        String csv=new String(exports.export(worker.getId(),"jobs",today,today).bytes(),StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("\uFEFF")); assertTrue(csv.contains("\"'=HYPERLINK(\"\""));
        assertFalse(csv.contains("Not worker data")); assertFalse(csv.contains("Foreign private work"));
        assertTrue(new String(exports.export(director.getId(),"jobs",today,today).bytes(),StandardCharsets.UTF_8).contains("Not worker data"));
        assertEquals(400,assertThrows(ApiException.class,()->exports.export(worker.getId(),"jobs",today,today.minusDays(1))).getStatus());
        assertEquals(400,assertThrows(ApiException.class,()->exports.export(worker.getId(),"unknown",today,today)).getStatus());
        assertEquals(400,assertThrows(ApiException.class,()->exports.export(worker.getId(),"jobs",LocalDate.MAX.minusDays(1),LocalDate.MAX.minusDays(1))).getStatus());
        var mvc=webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(get("/api/v1/reports/export").with(auth(worker)).header("X-Workspace-ID",tenant).param("from",today.toString()).param("to",today.toString()))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(header().string("Content-Type","text/csv;charset=UTF-8"));
        disableFeature(tenant,"JOBS");
        mvc.perform(get("/api/reports/export").with(auth(worker)).header("X-Workspace-ID",tenant)).andExpect(status().isForbidden());
        assertEquals(403,assertThrows(ApiException.class,()->exports.export(worker.getId(),"jobs",today,today)).getStatus());
    }

    @Test void platformAdminCannotUseCustomerNotificationOrExportServices() throws Exception {
        var admin=users.save(User.builder().username(UUID.randomUUID().toString()).passwordHash("unused").role(Role.ADMIN).build());
        Long tenant=tenant();
        var mvc=webAppContextSetup(context).apply(springSecurity()).build();
        for (String path:List.of("/api/v1/notifications","/api/notifications","/api/v1/reports/export","/api/reports/export","/api/v1/reports/preview")) {
            mvc.perform(get(path).with(auth(admin)).header("X-Workspace-ID",tenant)).andExpect(status().isForbidden());
        }
    }

    @Test void reportPreviewAndCsvUseTheSameScopeStatusAndDates() throws Exception {
        Long tenant=tenant(); var director=member(tenant,Role.DIRECTOR); var worker=member(tenant,Role.WORKER); var other=member(tenant,Role.WORKER);
        LocalDate today=LocalDate.now();
        var done=job(tenant,director,worker,"Completed worker report",today);
        job(tenant,director,other,"Other private row",today);
        jdbc.update("UPDATE jobs SET status='DONE' WHERE id=?",done.getId());
        var preview=exports.preview(worker.getId(),"jobs",today,today,"DONE");
        assertEquals(1,preview.total()); assertEquals(1L,preview.statusCounts().get("DONE"));
        assertEquals("Дууссан",preview.rows().getFirst()[2]);
        String csv=new String(exports.export(worker.getId(),"jobs",today,today,"DONE").bytes(),StandardCharsets.UTF_8);
        assertTrue(csv.contains("Completed worker report")); assertTrue(csv.contains("Дууссан")); assertFalse(csv.contains("Other private row"));
        assertEquals(0,exports.preview(worker.getId(),"jobs",today,today,"NEW").total());
        assertEquals(400,assertThrows(ApiException.class,()->exports.preview(worker.getId(),"requests",today,today,"DONE")).getStatus());
        var mvc=webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(get("/api/v1/reports/preview").with(auth(worker)).header("X-Workspace-ID",tenant).param("status","DONE").param("from",today.toString()).param("to",today.toString()))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"))
                .andExpect(jsonPath("$.data.total").value(1)).andExpect(jsonPath("$.data.rows[0][2]").value("Дууссан"));
        Long foreign=tenant();
        mvc.perform(get("/api/v1/reports/preview").with(auth(worker)).header("X-Workspace-ID",foreign)).andExpect(status().isForbidden());
        disableFeature(tenant,"JOBS");
        mvc.perform(get("/api/v1/reports/preview").with(auth(worker)).header("X-Workspace-ID",tenant)).andExpect(status().isForbidden());
    }

    @Test void previewShowsTwentyRowsButCountsTheWholeFilteredReport() {
        Long tenant=tenant(); var director=member(tenant,Role.DIRECTOR); var worker=member(tenant,Role.WORKER);
        LocalDate today=LocalDate.now();
        for (int i=0;i<23;i++) job(tenant,director,worker,"Report row " + i,today);
        var preview=exports.preview(worker.getId(),"jobs",today,today,null);
        assertEquals(23,preview.total()); assertEquals(20,preview.rows().size());
        assertEquals(23L,preview.statusCounts().get("NEW"));
        assertEquals(0,exports.preview(worker.getId(),"jobs",today.minusDays(2),today.minusDays(1),null).total());
    }
}
