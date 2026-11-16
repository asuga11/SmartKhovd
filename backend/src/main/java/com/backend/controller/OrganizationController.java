package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.ErpCoreDtos.CreateOrganizationRequest;
import com.backend.dto.WorkspaceDtos.WorkspaceResponse;
import com.backend.security.AuthUtils;
import com.backend.service.TenantProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/organizations")
@RequiredArgsConstructor
public class OrganizationController {
    private final TenantProfileService tenants;

    @PostMapping
    public ApiResponse<WorkspaceResponse> create(@Valid @RequestBody CreateOrganizationRequest request) {
        return ApiResponse.ok("Organization created", tenants.createOrganization(AuthUtils.currentUserId(), request));
    }
}
