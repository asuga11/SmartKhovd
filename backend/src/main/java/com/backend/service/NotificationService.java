package com.backend.service;

import com.backend.entity.Job;
import com.backend.entity.WorkRequest;
import com.backend.exception.ApiException;
import com.backend.security.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NotificationService {
    private final JdbcTemplate jdbc;
    private final TenantAccessService access;
    private final ModuleCatalogService modules;

    public record Item(Long id, String kind, String resourceType, Long resourceId, String title,
                       String message, LocalDateTime createdAt, LocalDateTime readAt) {}
    public record Inbox(List<Item> items, Long nextCursor, long unreadCount) {}
    public record Preferences(boolean remindersEnabled) {}

    private Long tenant(Long userId) {
        Long tenant = TenantContextHolder.requireTenantId();
        if (access.isPlatformAdmin(userId)) throw new ApiException(403, "ERP_ACCOUNT_REQUIRED");
        access.requireActiveMembership(userId, tenant);
        return tenant;
    }

    private String visibleResources(Long tenantId) {
        var enabled = modules.enabledFeatureCodes(tenantId);
        return "((resource_type='JOB' AND " + enabled.contains("JOBS")
                + ") OR (resource_type='REQUEST' AND " + enabled.contains("REQUESTS")
                + ") OR (resource_type='MEETING' AND " + enabled.contains("MEETINGS") + "))";
    }

    static String featureFor(String resourceType) {
        return switch (resourceType) {
            case "JOB" -> "JOBS";
            case "REQUEST" -> "REQUESTS";
            case "MEETING" -> "MEETINGS";
            default -> "";
        };
    }

    long unreadCount(Long tenantId, Long userId, String visible) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM app_notifications WHERE tenant_id=? AND user_id=? AND read_at IS NULL AND " + visible,
                Long.class, tenantId, userId);
    }

    long unreadCount(Long tenantId, Long userId) {
        return unreadCount(tenantId, userId, visibleResources(tenantId));
    }

    @Transactional(readOnly = true)
    public Inbox inbox(Long userId, Long before, int limit, boolean unreadOnly) {
        Long tenant = tenant(userId);
        if (limit < 1 || limit > 100 || before != null && before < 1) throw new ApiException(400, "INVALID_NOTIFICATION_PAGE");
        String visible = visibleResources(tenant);
        var rows = jdbc.query("SELECT * FROM app_notifications WHERE tenant_id=? AND user_id=? AND " + visible
                        + (unreadOnly ? " AND read_at IS NULL" : "")
                        + " AND (? IS NULL OR id<?) ORDER BY id DESC LIMIT ?",
                (rs, n) -> new Item(rs.getLong("id"), rs.getString("kind"), rs.getString("resource_type"), rs.getLong("resource_id"),
                        rs.getString("title"), rs.getString("message"), rs.getObject("created_at", LocalDateTime.class), rs.getObject("read_at", LocalDateTime.class)),
                tenant, userId, before, before, limit + 1);
        boolean more = rows.size() > limit;
        var items = more ? List.copyOf(rows.subList(0, limit)) : rows;
        return new Inbox(items, more ? items.getLast().id() : null, unreadCount(tenant, userId, visible));
    }

    @Transactional
    public void markRead(Long userId, Long id) {
        Long tenant = tenant(userId);
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM app_notifications WHERE id=? AND tenant_id=? AND user_id=? AND " + visibleResources(tenant),
                Integer.class, id, tenant, userId);
        if (exists == null || exists == 0) throw new ApiException(404, "NOTIFICATION_NOT_FOUND");
        jdbc.update("UPDATE app_notifications SET read_at=COALESCE(read_at,CURRENT_TIMESTAMP) WHERE id=? AND tenant_id=? AND user_id=?", id, tenant, userId);
    }

    @Transactional
    public void markAllRead(Long userId) {
        Long tenant = tenant(userId);
        jdbc.update("UPDATE app_notifications SET read_at=CURRENT_TIMESTAMP WHERE tenant_id=? AND user_id=? AND read_at IS NULL AND " + visibleResources(tenant), tenant, userId);
    }

    @Transactional(readOnly = true)
    public Preferences preferences(Long userId) {
        Long tenant = tenant(userId);
        return jdbc.query("SELECT reminders_enabled FROM app_notification_preferences WHERE tenant_id=? AND user_id=?",
                rs -> { return new Preferences(!rs.next() || rs.getBoolean(1)); }, tenant, userId);
    }

    @Transactional
    public Preferences updatePreferences(Long userId, boolean enabled) {
        Long tenant = tenant(userId);
        // Lock the membership to serialize the first preference insert as well as later updates.
        jdbc.queryForObject("SELECT id FROM iam_memberships WHERE tenant_id=? AND user_id=? FOR UPDATE", Long.class, tenant, userId);
        int updated = jdbc.update("UPDATE app_notification_preferences SET reminders_enabled=? WHERE tenant_id=? AND user_id=?", enabled, tenant, userId);
        if (updated == 0) {
            Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM app_notification_preferences WHERE tenant_id=? AND user_id=?", Integer.class, tenant, userId);
            if (exists == null || exists == 0) jdbc.update("INSERT INTO app_notification_preferences(tenant_id,user_id,reminders_enabled) VALUES(?,?,?)", tenant, userId, enabled);
        }
        return new Preferences(enabled);
    }

    /** Called inside the business transaction; a rolled-back action leaves no notification. */
    @Transactional
    public void create(Long tenant, Long recipient, String key, String kind, String type, Long resourceId, String title, String message) {
        if (recipient == null || access.workRole(recipient, tenant) == null) return;
        if (!modules.enabledFeatureCodes(tenant).contains(featureFor(type))) return;
        try {
            jdbc.update("INSERT INTO app_notifications(tenant_id,user_id,event_key,kind,resource_type,resource_id,title,message) VALUES(?,?,?,?,?,?,?,?)",
                    tenant, recipient, key, kind, type, resourceId, title, shorten(message, 400));
        } catch (DuplicateKeyException ignored) {
            // The durable event key makes concurrent reminder runs safe to repeat.
            return;
        }
        jdbc.update("""
                INSERT INTO app_push_deliveries(notification_id,device_id,registration_id)
                SELECT n.id,d.id,d.registration_id FROM app_notifications n
                JOIN app_push_devices d ON d.user_id=n.user_id AND d.active=TRUE
                WHERE n.tenant_id=? AND n.user_id=? AND n.event_key=?
                """, tenant, recipient, key);
    }

    private String shorten(String value, int length) {
        if (value == null) return "";
        return value.length() > length ? value.substring(0, length) : value;
    }

    private List<Long> directors(Long tenant) {
        return jdbc.query("""
                SELECT m.user_id FROM iam_memberships m JOIN users u ON u.id=m.user_id
                WHERE m.tenant_id=? AND m.status='ACTIVE' AND m.work_role='DIRECTOR' AND u.is_active=TRUE AND u.role<>'ADMIN'
                  AND (m.expires_at IS NULL OR m.expires_at>=CURRENT_DATE)
                """, (rs, n) -> rs.getLong(1), tenant);
    }

    @Transactional
    public void jobAssigned(Job job) {
        create(job.getTenantId(), job.getAssignedTo(), "assigned:" + UUID.randomUUID(), "JOB_ASSIGNED", "JOB", job.getId(),
                "Ажил хариуцууллаа", job.getTitle());
    }

    @Transactional
    public void jobCompleted(Job job) {
        String event = "completed:" + UUID.randomUUID();
        for (Long user : directors(job.getTenantId())) create(job.getTenantId(), user, event, "JOB_COMPLETED", "JOB", job.getId(),
                "Ажил дууслаа — баталгаажуулна уу", job.getTitle());
    }

    @Transactional
    public void jobConfirmed(Job job) {
        create(job.getTenantId(), job.getAssignedTo(), "confirmed:" + job.getId(), "JOB_CONFIRMED", "JOB", job.getId(),
                "Ажил баталгаажлаа", job.getTitle());
    }

    @Transactional
    public void jobCancelled(Job job, String reason) {
        create(job.getTenantId(), job.getAssignedTo(), "cancelled:" + job.getId(), "JOB_CANCELLED", "JOB", job.getId(),
                "Ажил цуцлагдлаа", job.getTitle() + " · " + reason);
    }

    @Transactional
    public void requestCreated(WorkRequest request) {
        for (Long user : directors(request.getTenantId())) create(request.getTenantId(), user, "request-created:" + request.getId(),
                "REQUEST_CREATED", "REQUEST", request.getId(), "Шинэ хүсэлт ирлээ", request.getTitle());
    }

    @Transactional
    public void requestDecided(WorkRequest request) {
        create(request.getTenantId(), request.getRequestedBy(), "request-decided:" + request.getId(), "REQUEST_DECIDED", "REQUEST", request.getId(),
                request.getStatus() == com.backend.enums.RequestStatus.ACCEPTED ? "Хүсэлтийг зөвшөөрлөө" : "Хүсэлтээс татгалзлаа", request.getTitle());
    }

    @Transactional
    public void meetingCreated(Long tenantId, Long organizerId, Long meetingId, String title, Set<Long> participants) {
        var recipients = participants != null ? participants : jdbc.query("""
                SELECT user_id FROM iam_memberships WHERE tenant_id=? AND user_id<>? AND status='ACTIVE'
                  AND (expires_at IS NULL OR expires_at>=CURRENT_DATE)
                """, (rs, row) -> rs.getLong(1), tenantId, organizerId);
        for (Long recipient : recipients) {
            if (recipient.equals(organizerId)) continue;
            create(tenantId, recipient, "meeting-created:" + meetingId, "MEETING_CREATED", "MEETING", meetingId,
                    "Шинэ хурал товлогдлоо", title);
        }
    }
}
