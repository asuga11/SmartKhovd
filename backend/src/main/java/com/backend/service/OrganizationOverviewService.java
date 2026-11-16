package com.backend.service;

import com.backend.dto.OrganizationOverviewDtos.*;
import com.backend.exception.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OrganizationOverviewService {
    private final OrganizationDepartmentService departments;
    private final JdbcTemplate jdbc;
    private final WorkspaceService workspaces;
    private final ModuleCatalogService modules;

    // A null selection means the whole organization; zero means no assigned department.
    public Overview overview(Long actorId, Long workspaceId, Long departmentId) {
        workspaces.ensureCanManageMembers(actorId, workspaceId);
        String type = jdbc.queryForObject("SELECT type FROM ten_tenants WHERE id=?", String.class, workspaceId);
        if (!"ORGANIZATION".equals(type)) throw new ApiException(400, "Хяналтыг зөвхөн байгууллагад ашиглана.");
        var enabled = modules.enabledFeatureCodes(workspaceId);
        var items = enabled.contains("DEPARTMENTS") ? departments.list(actorId, workspaceId) : java.util.List.<com.backend.dto.OrganizationDepartmentDtos.Response>of();
        if (departmentId != null && (departmentId < 0 || departmentId > 0 && items.stream().noneMatch(item -> item.id().equals(departmentId)))) {
            throw new ApiException(404, "Энэ байгууллагад хэлтэс олдсонгүй.");
        }
        var members = !enabled.contains("MEMBERS") ? java.util.List.<Member>of() : jdbc.query("""
                SELECT u.id,u.full_name,m.work_role AS role,m.position,m.department_id,d.name AS department_name
                FROM iam_memberships m JOIN users u ON u.id=m.user_id
                LEFT JOIN org_departments d ON d.id=m.department_id AND d.tenant_id=m.tenant_id
                WHERE m.tenant_id=? AND m.status='ACTIVE' AND u.is_active=TRUE
                  AND (m.expires_at IS NULL OR m.expires_at>=CURRENT_DATE)
                  AND u.role<>'ADMIN' AND m.role NOT IN ('PLATFORM_ADMIN','SUPER_ADMIN')
                  AND (? IS NULL OR m.department_id=? OR (?=0 AND m.department_id IS NULL))
                ORDER BY u.full_name,u.id
                """, (rs, row) -> new Member(rs.getLong("id"), rs.getString("full_name"), rs.getString("role"),
                rs.getString("position"), rs.getObject("department_id", Long.class), rs.getString("department_name")),
                workspaceId, departmentId, departmentId, departmentId);
        var jobs = !enabled.contains("JOBS") ? java.util.List.<Job>of() : jdbc.query("""
                SELECT j.id,j.job_code,j.title,j.status,j.is_confirmed,j.assigned_to,u.full_name,j.due_date,j.created_at,
                       m.department_id,d.name AS department_name
                FROM jobs j LEFT JOIN users u ON u.id=j.assigned_to
                LEFT JOIN iam_memberships m ON m.user_id=j.assigned_to AND m.tenant_id=j.tenant_id
                LEFT JOIN org_departments d ON d.id=m.department_id AND d.tenant_id=j.tenant_id
                WHERE j.tenant_id=? AND (? IS NULL OR m.department_id=? OR (?=0 AND m.department_id IS NULL))
                ORDER BY j.created_at DESC,j.id DESC
                """, (rs, row) -> new Job(rs.getLong("id"), rs.getString("job_code"), rs.getString("title"),
                rs.getString("status"), rs.getBoolean("is_confirmed"), rs.getObject("assigned_to", Long.class),
                rs.getString("full_name"), rs.getObject("due_date", java.time.LocalDate.class),
                rs.getObject("created_at", java.time.LocalDateTime.class),
                rs.getObject("department_id", Long.class), rs.getString("department_name")),
                workspaceId, departmentId, departmentId, departmentId);
        var requests = !enabled.contains("REQUESTS") ? java.util.List.<Request>of() : jdbc.query("""
                SELECT r.id,r.request_code,r.title,r.description,r.status,u.full_name,r.created_at,
                       m.department_id,d.name AS department_name
                FROM requests r LEFT JOIN users u ON u.id=r.requested_by
                LEFT JOIN iam_memberships m ON m.user_id=r.requested_by AND m.tenant_id=r.tenant_id
                LEFT JOIN org_departments d ON d.id=m.department_id AND d.tenant_id=r.tenant_id
                WHERE r.tenant_id=? AND (? IS NULL OR m.department_id=? OR (?=0 AND m.department_id IS NULL))
                ORDER BY r.created_at DESC,r.id DESC
                """, (rs, row) -> new Request(rs.getLong("id"), rs.getString("request_code"), rs.getString("title"),
                rs.getString("description"),
                rs.getString("status"), rs.getString("full_name"), rs.getObject("created_at", java.time.LocalDateTime.class),
                rs.getObject("department_id", Long.class), rs.getString("department_name")),
                workspaceId, departmentId, departmentId, departmentId);
        return new Overview(items, members, jobs, requests);
    }
}
