package com.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public class ErpCoreDtos {
    public record SwitchWorkspaceRequest(Long tenantId, String slug) {}

    public record CreateOrganizationRequest(
            @NotBlank @Size(max = 150) String name,
            @Size(max = 80) String slug,
            @Size(max = 80) String registrationNumber,
            @Size(max = 120) String industry,
            @Size(max = 255) String address,
            @Size(max = 30) String phone
    ) {}

    public record CreateClubRequest(
            @NotBlank @Size(max = 150) String name,
            @Size(max = 80) String slug,
            Long parentTenantId,
            @Size(max = 120) String category,
            @Size(max = 2000) String description
    ) {}

    public record TenantDetailResponse(
            Long id,
            String publicId,
            String name,
            String slug,
            String type,
            Long parentTenantId,
            String status,
            String role,
            String logoUrl
    ) {}

    public record CreateInvitationRequest(
            @NotBlank @Email @Size(max = 150) String email,
            @NotBlank @Pattern(regexp = "(?i)ORG_OWNER|ORG_ADMIN|ORG_MEMBER|CLUB_OWNER|CLUB_ADMIN|CLUB_MEMBER|MEMBER|HR_MANAGER|FINANCE_MANAGER")
            String role
    ) {}

    public record InvitationCreatedResponse(Long id, String email, String role, LocalDateTime expiresAt, String token) {}

    public record AcceptInvitationRequest(@NotBlank String token) {}

    public record RoleResponse(Long id, String code, String name, boolean systemRole, List<String> permissions) {}

    public record UpdateRolePermissionsRequest(List<@NotBlank String> permissionCodes) {}

    public record ModuleResponse(Long id, String code, String name, boolean core, String status) {}

    public record DashboardOverviewResponse(
            Long tenantId,
            String tenantName,
            String tenantType,
            long memberCount,
            long invitationCount,
            long enabledModuleCount,
            List<String> permissions
    ) {}

    public record AuditLogResponse(
            Long id,
            Long tenantId,
            Long actorUserId,
            String action,
            String resourceType,
            String resourceId,
            String details,
            LocalDateTime createdAt
    ) {}
}
