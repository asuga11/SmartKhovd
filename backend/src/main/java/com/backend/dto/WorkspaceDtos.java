package com.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.FutureOrPresent;
import java.time.LocalDate;

public class WorkspaceDtos {
    public record CreateWorkspaceRequest(
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Pattern(regexp = "(?i)ORGANIZATION|CLUB") String type,
            @Size(max = 80) String slug,
            Long parentTenantId,
            @Size(max = 40) java.util.List<@NotBlank @Size(max = 40) String> moduleCodes
    ) {
        public CreateWorkspaceRequest(String name, String type, String slug, Long parentTenantId) {
            this(name, type, slug, parentTenantId, null);
        }
    }

    public record WorkspaceResponse(
            Long id,
            String publicId,
            String name,
            String logoUrl,
            String slug,
            String type,
            Long parentTenantId,
            String role,
            java.util.List<String> moduleCodes,
            String workRole
    ) {
        public WorkspaceResponse(Long id, String publicId, String name, String logoUrl, String slug,
                                 String type, Long parentTenantId, String role, java.util.List<String> moduleCodes) {
            this(id, publicId, name, logoUrl, slug, type, parentTenantId, role, moduleCodes, "MEMBER");
        }
        public WorkspaceResponse(Long id, String publicId, String name, String logoUrl, String slug,
                                 String type, Long parentTenantId, String role) {
            this(id, publicId, name, logoUrl, slug, type, parentTenantId, role, null, "MEMBER");
        }
    }

    public record AddWorkspaceMemberRequest(
            @NotBlank @jakarta.validation.constraints.Email @Size(max = 150) String email,
            @Size(max = 30) String role,
            @FutureOrPresent LocalDate expiresAt
    ) {}

    public record MemberProfileRequest(
            @NotBlank @Size(max = 100) String username,
            @NotBlank @Size(max = 150) String fullName,
            @jakarta.validation.constraints.Email @Size(max = 150) String email,
            @Size(max = 30) String phone,
            @Size(max = 72) String password,
            @NotBlank @Pattern(regexp = "(?i)DIRECTOR|WORKER|SUPPORTER|MODERATOR|MEMBER") String role,
            Boolean isActive,
            @FutureOrPresent LocalDate membershipExpiresAt,
            @jakarta.validation.constraints.Positive Long departmentId,
            @Size(max = 150) String position
    ) {}

    public record MemberProfileResponse(Long id, String username, String fullName, String email, String phone,
            String role, boolean isActive, LocalDate membershipExpiresAt, String membershipRole,
            boolean protectedMember, java.util.List<String> workspaceNames,
            Long departmentId, String departmentName, String position) {}

    public record EmploymentResponse(Long departmentId, String departmentName, String position) {}

    public record UpdateWorkspaceMemberRequest(
            @NotBlank @Size(max = 30) String role,
            @FutureOrPresent LocalDate expiresAt
    ) {}

    public record CreateWorkspaceMemberRequest(
            @NotBlank @Size(max = 150) String fullName,
            @NotBlank @jakarta.validation.constraints.Email @Size(max = 100) String email,
            @Size(max = 30) String phone,
            @NotBlank @Size(min = 8, max = 72) String password,
            @Size(max = 30) String role,
            @FutureOrPresent LocalDate expiresAt,
            @Size(max = 100) String username,
            @Pattern(regexp = "(?i)DIRECTOR|WORKER|SUPPORTER|MODERATOR|MEMBER") String platformRole,
            @jakarta.validation.constraints.Positive Long departmentId,
            @Size(max = 150) String position
    ) {}

    public record WorkspaceMemberResponse(
            Long userId,
            String fullName,
            String email,
            String role,
            String status,
            LocalDate expiresAt,
            String username,
            String phone,
            Long departmentId,
            String departmentName,
            String position
    ) {
        public WorkspaceMemberResponse(Long userId, String fullName, String email, String role, String status, LocalDate expiresAt) {
            this(userId, fullName, email, role, status, expiresAt, null, null, null, null, null);
        }
    }
}
