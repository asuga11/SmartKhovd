package com.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Positive;

public class OrganizationDepartmentDtos {
    public record Request(
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 150) String name,
            @Size(max = 2000) String description,
            Boolean isActive,
            @Positive Long managerUserId,
            @Size(max = 150) String managerName,
            @Size(max = 100) String managerTitle
    ) {
        public Request(String code, String name, String description, Boolean isActive, Long managerUserId) {
            this(code, name, description, isActive, managerUserId, null, null);
        }
        public Request(String code, String name, String description, Boolean isActive, Long managerUserId, String managerName) {
            this(code, name, description, isActive, managerUserId, managerName, null);
        }
    }

    public record Response(Long id, Long workspaceId, String code, String name, String description, boolean isActive,
                           Long managerUserId, String managerName, String managerTitle) {}
}
