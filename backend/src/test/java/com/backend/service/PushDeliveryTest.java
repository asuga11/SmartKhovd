package com.backend.service;

import com.backend.dto.WorkspaceDtos.CreateWorkspaceRequest;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

@SpringBootTest
class PushDeliveryTest {
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired WorkspaceService workspaces;
    @Autowired TenantAccessService access;
    @Autowired ModuleCatalogService modules;
    @Autowired NotificationService notifications;
    @Autowired PushDeviceService devices;
    @Autowired ObjectMapper json;
    @Autowired PlatformTransactionManager transactions;

    @Test
    void deviceEndpointsAreAccountScopedAndLogoutDeactivatesRegistrations() throws Exception {
        var mvc = webAppContextSetup(context).apply(springSecurity()).build();
        User first = user(Role.WORKER);
        User second = user(Role.WORKER);
        User admin = user(Role.ADMIN);
        var registration = registration();
        String body = json.writeValueAsString(registration);
        String endpoint = "/api/v1/notifications/devices";
        mvc.perform(post(endpoint).contentType("application/json").content(body)).andExpect(status().isUnauthorized());
        mvc.perform(post(endpoint).with(auth(admin)).contentType("application/json").content(body)).andExpect(status().isForbidden());
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post(endpoint).with(auth(first)).header("X-Workspace-ID", 999)
                            .contentType("application/json").content(body))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.registered").value(true));
        }
        assertEquals(1, count("SELECT COUNT(*) FROM app_push_devices WHERE installation_id=?", registration.installationId()));
        mvc.perform(post(endpoint).with(auth(second)).contentType("application/json").content(body)).andExpect(status().isOk());
        mvc.perform(delete(endpoint + "/" + registration.installationId()).with(auth(first))).andExpect(status().isOk());
        assertEquals(1, count("SELECT COUNT(*) FROM app_push_devices WHERE user_id=? AND active=TRUE", second.getId()));
        mvc.perform(post("/api/v1/auth/logout").with(auth(second))).andExpect(status().isOk());
        assertEquals(0, count("SELECT COUNT(*) FROM app_push_devices WHERE user_id=? AND active=TRUE", second.getId()));
        mvc.perform(delete(endpoint + "/" + registration.installationId()).with(auth(second))).andExpect(status().isOk());
    }

    @Test
    void outboxRollsBackWithInboxAndWorkerRetriesAndChecksReceipts() throws Exception {
        User user = user(Role.DIRECTOR);
        Long tenant = workspaces.createWithoutLogo(user.getId(),
                new CreateWorkspaceRequest("Push workspace", "ORGANIZATION", null, null, List.of("JOBS"))).id();
        var first = registration();
        var second = registration();
        devices.register(user.getId(), first);
        devices.register(user.getId(), second);
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            notify(tenant, user, "rolled-back");
            tx.setRollbackOnly();
        });
        assertEquals(0, count("SELECT COUNT(*) FROM app_notifications WHERE tenant_id=?", tenant));
        notify(tenant, user, "test-event");
        notify(tenant, user, "test-event");
        Long notification = jdbc.queryForObject("SELECT id FROM app_notifications WHERE tenant_id=?", Long.class, tenant);
        assertEquals(2, count("SELECT COUNT(*) FROM app_push_deliveries WHERE notification_id=?", notification));

        var expo = mock(ExpoPushClient.class);
        when(expo.send(anyMap())).thenAnswer(invocation -> {
            Map<String, Object> payload = invocation.getArgument(0);
            if (first.expoPushToken().equals(payload.get("to"))) {
                throw new IOException("Temporary failure");
            }
            assertEquals(1L, payload.get("badge"));
            assertEquals(notification.toString(), ((Map<?, ?>) payload.get("data")).get("notificationId"));
            assertFalse(payload.containsValue("Private job title"));
            return json.readTree("{\"status\":\"ok\",\"id\":\"ticket-2\"}");
        });
        var worker = new PushDeliveryWorker(jdbc, expo, access, modules, notifications);
        worker.dispatch();
        assertEquals(1, count("SELECT COUNT(*) FROM app_push_deliveries WHERE notification_id=? AND status='PENDING' AND attempts=1", notification));
        assertEquals(1, count("SELECT COUNT(*) FROM app_push_deliveries WHERE notification_id=? AND status='RECEIPT'", notification));

        // A token rotation after Expo accepted the push must survive the old token's failed receipt.
        var rotated = new PushDeviceService.Registration(second.installationId(), "ExpoPushToken[" + UUID.randomUUID() + "]", "android", second.projectId());
        devices.register(user.getId(), rotated);
        devices.unregister(user.getId(), first.installationId());
        when(expo.receipt("ticket-2")).thenReturn(json.readTree("{\"status\":\"error\",\"details\":{\"error\":\"DeviceNotRegistered\"}}"));
        jdbc.update("UPDATE app_push_deliveries SET next_attempt_at=? WHERE notification_id=?", LocalDateTime.now().minusSeconds(2), notification);
        worker.dispatch();
        assertEquals(1, count("SELECT COUNT(*) FROM app_push_deliveries WHERE notification_id=? AND status='FAILED'", notification));
        assertEquals(1, count("SELECT COUNT(*) FROM app_push_deliveries WHERE notification_id=? AND status='SKIPPED'", notification));
        assertEquals(1, count("SELECT COUNT(*) FROM app_push_devices WHERE user_id=? AND active=TRUE", user.getId()));
        verify(expo, times(2)).send(anyMap());
    }

    private void notify(Long tenant, User user, String event) {
        notifications.create(tenant, user.getId(), event, "JOB_ASSIGNED", "JOB", 42L, "Ажил хариуцууллаа", "Private job title");
    }

    private int count(String sql, Object... params) {
        return jdbc.queryForObject(sql, Integer.class, params);
    }

    private User user(Role role) {
        return users.save(User.builder().username(UUID.randomUUID().toString()).passwordHash("unused").role(role).build());
    }

    private PushDeviceService.Registration registration() {
        return new PushDeviceService.Registration(UUID.randomUUID().toString(),
                "ExponentPushToken[" + UUID.randomUUID() + "]", "android", UUID.randomUUID().toString());
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor auth(User user) {
        return authentication(new UsernamePasswordAuthenticationToken(user.getId(), null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole()))));
    }
}
