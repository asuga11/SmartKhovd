package com.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PushDeliveryWorker {
    private static final int MAX_ATTEMPTS = 8;
    private final JdbcTemplate jdbc;
    private final ExpoPushClient expo;
    private final TenantAccessService access;
    private final ModuleCatalogService modules;
    private final NotificationService notifications;

    @Value("${app.push.enabled:false}")
    private boolean enabled;

    private record Delivery(long notificationId, long deviceId, String status, int attempts, String ticket,
                            String registration, LocalDateTime createdAt) {}
    private record Recipient(long userId, long workspaceId, String kind, String resourceType,
                             long resourceId, String title, String token, boolean remindersEnabled) {}

    @Scheduled(fixedDelayString = "${app.push.poll-ms:3000}", initialDelayString = "${app.push.poll-ms:3000}")
    public void run() {
        if (enabled) dispatch();
    }

    @Scheduled(fixedDelay = 86_400_000, initialDelay = 60_000)
    public void pruneOldDeliveries() {
        jdbc.update("DELETE FROM app_push_deliveries WHERE created_at<?", LocalDateTime.now().minusDays(7));
    }

    void dispatch() {
        var now = LocalDateTime.now();
        var batch = jdbc.query("""
                SELECT notification_id,device_id,status,attempts,ticket_id,registration_id,created_at
                FROM app_push_deliveries WHERE status IN ('PENDING','RECEIPT') AND next_attempt_at<=?
                  AND (lease_until IS NULL OR lease_until<=?)
                ORDER BY next_attempt_at,notification_id,device_id LIMIT 20
                """, (rs, row) -> new Delivery(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getInt(4),
                rs.getString(5), rs.getString(6), rs.getObject(7, LocalDateTime.class)), now, now);
        for (var delivery : batch) {
            if (Thread.currentThread().isInterrupted()) return;
            String lease = UUID.randomUUID().toString();
            var claimedAt = LocalDateTime.now();
            int claimed = jdbc.update("""
                    UPDATE app_push_deliveries SET lease_id=?,lease_until=? WHERE notification_id=? AND device_id=?
                      AND status=? AND attempts=? AND next_attempt_at<=? AND (lease_until IS NULL OR lease_until<=?)
                    """, lease, claimedAt.plusMinutes(2), delivery.notificationId(), delivery.deviceId(),
                    delivery.status(), delivery.attempts(), claimedAt, claimedAt);
            if (claimed == 1) deliver(delivery, lease);
        }
    }

    private void deliver(Delivery delivery, String lease) {
        var now = LocalDateTime.now();
        boolean receipt = "RECEIPT".equals(delivery.status());
        if (delivery.createdAt().isBefore(now.minusHours(23))) {
            complete(delivery, lease, "FAILED", delivery.ticket(), now, delivery.attempts());
            return;
        }
        try {
            if (receipt) {
                var result = expo.receipt(delivery.ticket());
                if (result.isMissingNode()) retry(delivery, lease, now);
                else finish(delivery, lease, result, now, true);
            } else {
                var recipient = recipient(delivery);
                if (!eligible(recipient)) {
                    complete(delivery, lease, "SKIPPED", null, now, delivery.attempts());
                    return;
                }
                long unread = notifications.unreadCount(recipient.workspaceId(), recipient.userId());
                var payload = Map.<String, Object>of(
                        "to", recipient.token(), "title", recipient.title(), "body", "ERP-д мэдэгдлээ шалгана уу.",
                        "sound", "default", "channelId", "erp-updates", "badge", unread, "ttl", 3600,
                        "data", Map.of("source", "smartkhovd", "notificationId", Long.toString(delivery.notificationId()),
                                "userId", Long.toString(recipient.userId()), "workspaceId", Long.toString(recipient.workspaceId()),
                                "resourceType", recipient.resourceType(), "resourceId", Long.toString(recipient.resourceId())));
                finish(delivery, lease, expo.send(payload), now, false);
            }
        } catch (ExpoPushClient.Rejected e) {
            log.warn("Push delivery rejected for notification {}: {}", delivery.notificationId(), e.getMessage());
            complete(delivery, lease, "FAILED", delivery.ticket(), now, delivery.attempts());
        } catch (IOException e) {
            retry(delivery, lease, now);
        } catch (InterruptedException e) {
            retry(delivery, lease, now);
            Thread.currentThread().interrupt();
        }
    }

    private Recipient recipient(Delivery delivery) {
        return jdbc.query("""
                SELECT n.user_id,n.tenant_id,n.kind,n.resource_type,n.resource_id,n.title,d.token,
                       COALESCE(p.reminders_enabled,TRUE)
                FROM app_notifications n JOIN app_push_devices d ON d.user_id=n.user_id
                LEFT JOIN app_notification_preferences p ON p.tenant_id=n.tenant_id AND p.user_id=n.user_id
                WHERE n.id=? AND d.id=? AND d.active=TRUE AND d.registration_id=? AND n.read_at IS NULL
                """, rs -> rs.next() ? new Recipient(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4),
                rs.getLong(5), rs.getString(6), rs.getString(7), rs.getBoolean(8)) : null,
                delivery.notificationId(), delivery.deviceId(), delivery.registration());
    }

    private boolean eligible(Recipient recipient) {
        if (recipient == null || access.workRole(recipient.userId(), recipient.workspaceId()) == null) return false;
        if (!modules.enabledFeatureCodes(recipient.workspaceId()).contains(NotificationService.featureFor(recipient.resourceType()))) return false;
        return recipient.remindersEnabled() || !("JOB_DUE_SOON".equals(recipient.kind()) || "JOB_OVERDUE".equals(recipient.kind()));
    }

    private void finish(Delivery delivery, String lease, JsonNode result, LocalDateTime now, boolean receipt) {
        String status = result.path("status").asText();
        if ("ok".equals(status)) {
            String ticket = receipt ? delivery.ticket() : result.path("id").asText();
            if (ticket.isBlank() || ticket.length() > 100) {
                retry(delivery, lease, now);
                return;
            }
            complete(delivery, lease, receipt ? "DELIVERED" : "RECEIPT", ticket, now.plusMinutes(15), 0);
            return;
        }
        String reason = result.path("details").path("error").asText();
        if (!"error".equals(status) || "MessageRateExceeded".equals(reason) && !receipt) {
            retry(delivery, lease, now);
            return;
        }
        if ("DeviceNotRegistered".equals(reason)) {
            jdbc.update("""
                    UPDATE app_push_devices SET active=FALSE,token_hash=NULL,updated_at=CURRENT_TIMESTAMP
                    WHERE id=? AND registration_id=? AND active=TRUE
                    """, delivery.deviceId(), delivery.registration());
        } else {
            log.warn("Expo reported a failed push for notification {} (receipt: {})", delivery.notificationId(), receipt);
        }
        complete(delivery, lease, "FAILED", delivery.ticket(), now, delivery.attempts());
    }

    private void retry(Delivery delivery, String lease, LocalDateTime now) {
        int attempts = delivery.attempts() + 1;
        String status = attempts < MAX_ATTEMPTS ? delivery.status() : "FAILED";
        complete(delivery, lease, status, delivery.ticket(), now.plusSeconds(30L << (attempts - 1)), attempts);
    }

    private void complete(Delivery delivery, String lease, String status, String ticket, LocalDateTime next, int attempts) {
        jdbc.update("""
                UPDATE app_push_deliveries SET status=?,ticket_id=?,next_attempt_at=?,attempts=?,lease_id=NULL,lease_until=NULL
                WHERE notification_id=? AND device_id=? AND lease_id=?
                """, status, ticket, next, attempts, delivery.notificationId(), delivery.deviceId(), lease);
    }
}
