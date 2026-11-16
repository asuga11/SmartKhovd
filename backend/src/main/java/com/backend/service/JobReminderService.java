package com.backend.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;

@Service
@RequiredArgsConstructor
public class JobReminderService {
    private final JdbcTemplate jdbc;
    private final NotificationService notifications;
    @Value("${app.reminders.enabled:true}") private boolean enabled;
    @Value("${app.reminders.zone:Asia/Hovd}") private String zone;

    @Scheduled(fixedDelayString="${app.reminders.delay-ms:900000}", initialDelayString="${app.reminders.initial-delay-ms:60000}")
    public void scheduled() { if (enabled) generate(LocalDate.now(ZoneId.of(zone))); }

    private record Due(Long id, Long tenant, Long user, String title, LocalDate date) {}

    public int generate(LocalDate today) {
        long cursor = 0;
        int processed = 0;
        while (true) {
            var jobs = jdbc.query("""
                    SELECT j.id,j.tenant_id,j.assigned_to,j.title,j.due_date FROM jobs j
                    JOIN ten_tenants t ON t.id=j.tenant_id AND t.status='ACTIVE'
                    JOIN users u ON u.id=j.assigned_to AND u.is_active=TRUE AND u.role<>'ADMIN'
                    JOIN iam_memberships m ON m.user_id=j.assigned_to AND m.tenant_id=j.tenant_id AND m.status='ACTIVE'
                    LEFT JOIN app_notification_preferences p ON p.tenant_id=j.tenant_id AND p.user_id=j.assigned_to
                    WHERE j.id>? AND j.due_date<=? AND j.status NOT IN ('DONE','CANCELLED') AND j.is_confirmed=FALSE
                      AND (m.expires_at IS NULL OR m.expires_at>=?) AND COALESCE(p.reminders_enabled,TRUE)=TRUE
                      AND (NOT EXISTS (SELECT 1 FROM ten_settings s WHERE s.tenant_id=j.tenant_id AND s.setting_key='features.configured')
                        OR EXISTS (SELECT 1 FROM mod_tenant_modules tm JOIN mod_modules mm ON mm.id=tm.module_id
                                   WHERE tm.tenant_id=j.tenant_id AND mm.code='JOBS' AND tm.status='ENABLED'))
                    ORDER BY j.id LIMIT 500
                    """, (rs, n) -> new Due(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getString(4), rs.getObject(5, LocalDate.class)),
                    cursor, today.plusDays(1), today);
            for (Due job : jobs) {
                boolean overdue = job.date().isBefore(today);
                String kind = overdue ? "JOB_OVERDUE" : "JOB_DUE_SOON";
                notifications.create(job.tenant(), job.user(), kind + ":" + job.id() + ":" + job.date() + ":" + today,
                        kind, "JOB", job.id(), overdue ? "Ажлын хугацаа хэтэрсэн" : "Ажлын хугацаа дөхөж байна",
                        job.title() + " · Дуусгах огноо: " + job.date());
                processed++;
            }
            if (jobs.size() < 500) return processed;
            cursor = jobs.getLast().id();
        }
    }
}
