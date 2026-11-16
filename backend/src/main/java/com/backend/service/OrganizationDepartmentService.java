package com.backend.service;

import com.backend.dto.OrganizationDepartmentDtos.Request;
import com.backend.dto.OrganizationDepartmentDtos.Response;
import com.backend.exception.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class OrganizationDepartmentService {
    private final JdbcTemplate jdbc;
    private final WorkspaceService workspaces;
    private final AuditLogService audit;
    private static final String SELECT = """
            SELECT d.*, COALESCE(NULLIF(TRIM(d.manager_name),''), NULLIF(u.full_name,''), u.email, u.username) AS display_manager_name
            FROM org_departments d LEFT JOIN users u ON u.id=d.manager_user_id
            """;
    private static final RowMapper<Response> MAPPER = (rs, row) -> new Response(
            rs.getLong("id"), rs.getLong("tenant_id"), rs.getString("code"),
            rs.getString("name"), rs.getString("description"), rs.getBoolean("is_active"),
            rs.getObject("manager_user_id", Long.class), rs.getString("display_manager_name"),
            rs.getString("manager_title") == null || rs.getString("manager_title").isBlank() ? "Хэлтсийн удирдлага" : rs.getString("manager_title"));

    private String managerName(Request request) {
        return request.managerName() == null || request.managerName().isBlank() ? null : request.managerName().trim();
    }

    private String managerTitle(Request request) {
        return request.managerTitle() == null || request.managerTitle().isBlank() ? null : request.managerTitle().trim();
    }

    private void validateManager(Long workspaceId, Long userId) {
        if (userId == null) return;
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM iam_memberships m JOIN users u ON u.id=m.user_id
                WHERE m.tenant_id=? AND m.user_id=? AND m.status='ACTIVE' AND u.is_active=TRUE
                AND (m.expires_at IS NULL OR m.expires_at>=CURRENT_DATE)
                """, Integer.class, workspaceId, userId);
        if (count == null || count == 0) throw new ApiException(400, "Удирдлагыг энэ нэгжийн идэвхтэй гишүүдээс сонгоно уу.");
    }

    private void requireWorkspaceAccess(Long actorId, Long workspaceId) {
        String role = jdbc.query("SELECT role FROM users WHERE id=? AND is_active=TRUE",
                rs -> rs.next() ? rs.getString(1) : null, actorId);
        if (role == null || "ADMIN".equals(role)) throw new ApiException(403, "WORKSPACE_MANAGEMENT_ONLY");
        Integer membership = jdbc.queryForObject("""
                SELECT COUNT(*) FROM iam_memberships m JOIN ten_tenants t ON t.id=m.tenant_id
                WHERE m.user_id=? AND m.tenant_id=? AND m.status='ACTIVE' AND t.status='ACTIVE'
                AND (m.expires_at IS NULL OR m.expires_at>=CURRENT_DATE)
                """, Integer.class, actorId, workspaceId);
        if (membership == null || membership == 0) throw new ApiException(403, "ACTIVE_WORKSPACE_MEMBERSHIP_REQUIRED");
        String type = jdbc.query("SELECT type FROM ten_tenants WHERE id=? AND status='ACTIVE'",
                rs -> rs.next() ? rs.getString(1) : null, workspaceId);
        if (type == null) throw new ApiException(404, "Байгууллага эсвэл клуб олдсонгүй.");
        if (!List.of("ORGANIZATION", "CLUB").contains(type)) throw new ApiException(400, "Хэлтэс үүсгэх байгууллага эсвэл клуб сонгоно уу.");
    }

    private void requireWorkspaceManagement(Long actorId, Long workspaceId) {
        requireWorkspaceAccess(actorId, workspaceId);
        workspaces.ensureCanManageMembers(actorId, workspaceId);
    }

    public List<Response> list(Long actorId, Long workspaceId) {
        requireWorkspaceAccess(actorId, workspaceId);
        return jdbc.query(SELECT + " WHERE d.tenant_id=? ORDER BY d.name,d.id", MAPPER, workspaceId);
    }

    private Response find(Long workspaceId, Long id) {
        return jdbc.query(SELECT + " WHERE d.tenant_id=? AND d.id=?", MAPPER, workspaceId, id)
                .stream().findFirst().orElseThrow(() -> new ApiException(404, "Хэлтэс олдсонгүй."));
    }

    @Transactional
    public Response create(Long actorId, Long workspaceId, Request request) {
        requireWorkspaceManagement(actorId, workspaceId);
        validateManager(workspaceId, request.managerUserId());
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        try {
            jdbc.update("INSERT INTO org_departments(tenant_id,code,name,description,is_active,manager_user_id,manager_name,manager_title) VALUES(?,?,?,?,?,?,?,?)",
                    workspaceId, code, request.name().trim(), request.description(), request.isActive() == null || request.isActive(), request.managerUserId(), managerName(request), managerTitle(request));
        } catch (DuplicateKeyException e) {
            throw new ApiException(409, "Энэ нэгжид хэлтсийн код эсвэл нэр давхцаж байна.");
        }
        Response created = jdbc.queryForObject(SELECT + " WHERE d.tenant_id=? AND d.code=?", MAPPER, workspaceId, code);
        audit.record(workspaceId, actorId, "DEPARTMENT_CREATED", "organization_department", created.id().toString(), code);
        return created;
    }

    @Transactional
    public Response update(Long actorId, Long workspaceId, Long id, Request request) {
        requireWorkspaceManagement(actorId, workspaceId);
        Response previous = find(workspaceId, id);
        validateManager(workspaceId, request.managerUserId());
        try {
            jdbc.update("""
                    UPDATE org_departments SET code=?,name=?,description=?,is_active=?,manager_user_id=?,manager_name=?,manager_title=?,updated_at=CURRENT_TIMESTAMP
                    WHERE tenant_id=? AND id=?
                    """, request.code().trim().toUpperCase(Locale.ROOT), request.name().trim(), request.description(),
                    request.isActive() == null ? previous.isActive() : request.isActive(), request.managerUserId(), managerName(request), managerTitle(request), workspaceId, id);
        } catch (DuplicateKeyException e) {
            throw new ApiException(409, "Энэ нэгжид хэлтсийн код эсвэл нэр давхцаж байна.");
        }
        audit.record(workspaceId, actorId, "DEPARTMENT_UPDATED", "organization_department", id.toString(), null);
        return find(workspaceId, id);
    }

    @Transactional
    public void delete(Long actorId, Long workspaceId, Long id) {
        requireWorkspaceManagement(actorId, workspaceId);
        find(workspaceId, id);
        jdbc.update("DELETE FROM org_departments WHERE tenant_id=? AND id=?", workspaceId, id);
        audit.record(workspaceId, actorId, "DEPARTMENT_DELETED", "organization_department", id.toString(), null);
    }
}
