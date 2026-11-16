package com.backend.service;

import com.backend.dto.ErpCoreDtos.AcceptInvitationRequest;
import com.backend.dto.ErpCoreDtos.CreateInvitationRequest;
import com.backend.dto.ErpCoreDtos.InvitationCreatedResponse;
import com.backend.dto.WorkspaceDtos.WorkspaceResponse;
import com.backend.exception.ApiException;
import com.backend.security.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class InvitationService {
    private final JdbcTemplate jdbc;
    private final TenantAccessService access;
    private final AuditLogService audit;
    private final WorkspaceService workspaces;

    @Transactional
    public InvitationCreatedResponse create(Long actorId, CreateInvitationRequest request) {
        Long tenantId = TenantContextHolder.requireTenantId();
        access.requirePermission(actorId, tenantId, "membership.invite");
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String role = workspaces.resolveMemberRole(tenantId, request.role(), true);
        String token = randomToken();
        LocalDateTime expiresAt = LocalDateTime.now().plusDays(7);
        jdbc.update("""
                INSERT INTO iam_invitations(tenant_id,email,token_hash,role_code,invited_by,expires_at,status)
                VALUES(?,?,?,?,?,?, 'PENDING')
                """, tenantId, email, AuthService.sha256(token), role, actorId, expiresAt);
        Long id = jdbc.queryForObject("SELECT id FROM iam_invitations WHERE token_hash=?", Long.class, AuthService.sha256(token));
        audit.record(tenantId, actorId, "INVITATION_CREATED", "invitation", String.valueOf(id), email);
        return new InvitationCreatedResponse(id, email, role, expiresAt, token);
    }

    @Transactional
    public WorkspaceResponse accept(Long userId, AcceptInvitationRequest request) {
        String hash = AuthService.sha256(request.token().trim());
        var rows = jdbc.query("""
                SELECT id, tenant_id, email, role_code, expires_at, status
                FROM iam_invitations WHERE token_hash=? FOR UPDATE
                """, (rs, row) -> new Object[]{
                rs.getLong("id"), rs.getLong("tenant_id"), rs.getString("email"),
                rs.getString("role_code"), rs.getTimestamp("expires_at").toLocalDateTime(), rs.getString("status")
        }, hash);
        if (rows.isEmpty()) throw new ApiException(404, "INVITATION_NOT_FOUND");
        Object[] invitation = rows.get(0);
        if (!"PENDING".equals(invitation[5])) throw new ApiException(409, "INVITATION_NOT_PENDING");
        if (((LocalDateTime) invitation[4]).isBefore(LocalDateTime.now())) {
            throw new ApiException(410, "INVITATION_EXPIRED");
        }
        String userEmail = jdbc.query("SELECT email FROM users WHERE id=? AND is_active=TRUE",
                rs -> rs.next() ? rs.getString(1) : null, userId);
        if (userEmail == null || !userEmail.trim().equalsIgnoreCase((String) invitation[2])) {
            throw new ApiException(403, "INVITATION_EMAIL_MISMATCH");
        }
        Long tenantId = (Long) invitation[1];
        String role = (String) invitation[3];
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM iam_memberships WHERE user_id=? AND tenant_id=?",
                Integer.class, userId, tenantId);
        if (existing != null && existing > 0) {
            Integer activeOrOwner = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM iam_memberships WHERE user_id=? AND tenant_id=?
                    AND ((status='ACTIVE' AND (expires_at IS NULL OR expires_at>=CURRENT_DATE)) OR role IN ('ORG_OWNER','CLUB_OWNER'))
                    """, Integer.class, userId, tenantId);
            if (activeOrOwner != null && activeOrOwner > 0) throw new ApiException(409, "USER_ALREADY_MEMBER");
            jdbc.update("UPDATE iam_memberships SET role=?, status='ACTIVE', expires_at=NULL, work_role='MEMBER' WHERE user_id=? AND tenant_id=?",
                    role, userId, tenantId);
        } else {
            // A newly accepted membership starts without work-management privileges.
            jdbc.update("INSERT INTO iam_memberships(user_id,tenant_id,role,status,work_role) VALUES(?,?,?,'ACTIVE','MEMBER')",
                    userId, tenantId, role);
        }
        jdbc.update("UPDATE iam_invitations SET status='ACCEPTED' WHERE id=?", invitation[0]);
        audit.record(tenantId, userId, "INVITATION_ACCEPTED", "invitation", String.valueOf(invitation[0]), null);
        return workspaces.switchTo(userId, tenantId);
    }

    private static String randomToken() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
