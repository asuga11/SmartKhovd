package com.backend.service;

import com.backend.exception.ApiException;
import com.backend.security.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ReportExportService {
    private final JdbcTemplate jdbc;
    private final TenantAccessService access;
    private final ModuleCatalogService modules;
    private final AuditLogService audit;
    private static final int MAX_ROWS = 10_000;

    public record Export(String filename, byte[] bytes) {}
    public record Preview(String filename, String[] headings, List<String[]> rows, int total,
                          java.util.Map<String, Long> statusCounts) {}
    private record Report(String filename, String[] headings, List<String[]> rows, LocalDate start, LocalDate end) {}

    @Transactional
    public Export export(Long actor, String type, LocalDate from, LocalDate to) {
        return export(actor, type, from, to, null);
    }

    @Transactional
    public Export export(Long actor, String type, LocalDate from, LocalDate to, String status) {
        Report report = load(actor, type, from, to, status);
        StringBuilder csv = new StringBuilder("\uFEFF");
        appendRow(csv, report.headings());
        report.rows().forEach(row -> appendRow(csv, displayRow(row, type)));
        audit.record(TenantContextHolder.requireTenantId(), actor, "REPORT_EXPORTED", type, null,
                report.start() + ".." + report.end() + "; status=" + status + "; rows=" + report.rows().size());
        return new Export(report.filename(), csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    @Transactional(readOnly = true)
    public Preview preview(Long actor, String type, LocalDate from, LocalDate to, String status) {
        Report report = load(actor, type, from, to, status);
        var counts = new java.util.LinkedHashMap<String, Long>();
        report.rows().forEach(row -> counts.merge(row[2], 1L, Long::sum));
        return new Preview(report.filename(), report.headings(), report.rows().stream().limit(20).map(row -> displayRow(row, type)).toList(),
                report.rows().size(), counts);
    }

    private String[] displayRow(String[] source, String type) {
        String[] row = source.clone();
        row[2] = switch (row[2]) {
            case "NEW" -> "requests".equals(type) ? "Хүлээгдэж буй" : "Шинэ";
            case "ACCEPTED" -> "requests".equals(type) ? "Зөвшөөрсөн" : "Хүлээн авсан";
            case "IN_PROGRESS" -> "Хийгдэж буй";
            case "DONE" -> "Дууссан";
            case "CANCELLED" -> "Цуцалсан";
            case "REJECTED" -> "Татгалзсан";
            default -> row[2];
        };
        return row;
    }

    private Report load(Long actor, String type, LocalDate from, LocalDate to, String status) {
        Long tenant = TenantContextHolder.requireTenantId();
        if (access.isPlatformAdmin(actor)) throw new ApiException(403, "ERP_ACCOUNT_REQUIRED");
        access.requireActiveMembership(actor, tenant);
        String feature = switch (type) {
            case "jobs" -> "JOBS";
            case "requests" -> "REQUESTS";
            default -> throw new ApiException(400, "INVALID_REPORT_TYPE");
        };
        var enabled = modules.enabledFeatureCodes(tenant);
        if (!enabled.contains("REPORTS") || !enabled.contains(feature)) throw new ApiException(403, "WORKSPACE_FEATURE_DISABLED");
        String filter = status == null || status.isBlank() ? null : status.trim().toUpperCase(java.util.Locale.ROOT);
        var allowed = "jobs".equals(type) ? java.util.Set.of("NEW", "ACCEPTED", "IN_PROGRESS", "DONE", "CANCELLED")
                : java.util.Set.of("NEW", "ACCEPTED", "REJECTED");
        if (filter != null && !allowed.contains(filter)) throw new ApiException(400, "INVALID_REPORT_STATUS");
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        if (end.isBefore(start) || ChronoUnit.DAYS.between(start, end) >= 366
                || start.isBefore(LocalDate.of(1000,1,1)) || end.isAfter(LocalDate.of(9999,12,30))) {
            throw new ApiException(400, "Огнооны хүрээ зөв, 366 хоногоос хэтрэхгүй байна.");
        }
        String role = access.workRole(actor, tenant);
        boolean manager = "DIRECTOR".equals(role) || "SUPPORTER".equals(role);
        List<String[]> rows;
        String[] headings;
        if ("jobs".equals(type)) {
            headings = new String[]{"Код", "Ажлын нэр", "Төлөв", "Хариуцагч", "Ангилал", "Дуусгах огноо", "Бүртгэсэн", "Баталгаажсан"};
            rows = jdbc.query("""
                    SELECT j.job_code,j.title,j.status,u.full_name,d.name,j.due_date,j.created_at,j.is_confirmed
                    FROM jobs j LEFT JOIN users u ON u.id=j.assigned_to
                    LEFT JOIN departments d ON d.id=j.department_id AND d.tenant_id=j.tenant_id
                    WHERE j.tenant_id=? AND j.created_at>=? AND j.created_at<?
                      AND (?=TRUE OR j.created_by=? OR j.assigned_to=?)
                      AND (? IS NULL OR j.status=?)
                    ORDER BY j.created_at,j.id LIMIT ?
                    """, (rs, n) -> new String[]{rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),timestamp(rs.getTimestamp(7)),rs.getBoolean(8) ? "Тийм" : "Үгүй"},
                    tenant,java.sql.Timestamp.valueOf(start.atStartOfDay()),java.sql.Timestamp.valueOf(end.plusDays(1).atStartOfDay()),manager,actor,actor,filter,filter,MAX_ROWS+1);
        } else {
            headings = new String[]{"Код", "Хүсэлтийн нэр", "Төлөв", "Илгээсэн", "Ангилал", "Бүртгэсэн", "Шийдвэрлэсэн"};
            rows = jdbc.query("""
                    SELECT r.request_code,r.title,r.status,u.full_name,d.name,r.created_at,r.accepted_at
                    FROM requests r LEFT JOIN users u ON u.id=r.requested_by
                    LEFT JOIN departments d ON d.id=r.department_id AND d.tenant_id=r.tenant_id
                    WHERE r.tenant_id=? AND r.created_at>=? AND r.created_at<? AND (?=TRUE OR r.requested_by=?)
                      AND (? IS NULL OR r.status=?)
                    ORDER BY r.created_at,r.id LIMIT ?
                    """, (rs,n) -> new String[]{rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),timestamp(rs.getTimestamp(6)),timestamp(rs.getTimestamp(7))},
                    tenant,java.sql.Timestamp.valueOf(start.atStartOfDay()),java.sql.Timestamp.valueOf(end.plusDays(1).atStartOfDay()),manager,actor,filter,filter,MAX_ROWS+1);
        }
        if (rows.size() > MAX_ROWS) throw new ApiException(400, "Тайлан 10,000 мөрөөс хэтэрлээ. Огнооны хүрээг багасгана уу.");
        return new Report(type + "-" + start + "-" + end + (filter == null ? "" : "-" + filter.toLowerCase(java.util.Locale.ROOT)) + ".csv", headings, rows, start, end);
    }

    private static void appendRow(StringBuilder csv, String[] values) {
        for (int i=0; i<values.length; i++) {
            if (i>0) csv.append(',');
            csv.append(cell(values[i]));
        }
        csv.append("\r\n");
    }

    private static String timestamp(java.sql.Timestamp value) {
        return value == null ? "" : value.toLocalDateTime().toString();
    }

    static String cell(String value) {
        String text = value == null ? "" : value;
        String leading = text.replaceFirst("^[\\s\\uFEFF]*", "");
        if ((!leading.isEmpty() && "=+-@".indexOf(leading.charAt(0)) >= 0)
                || !text.isEmpty() && "\t\r\n".indexOf(text.charAt(0)) >= 0) text = "'" + text;
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }
}
