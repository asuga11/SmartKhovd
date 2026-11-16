package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.OrganizationOverviewDtos.Overview;
import com.backend.security.AuthUtils;
import com.backend.service.OrganizationOverviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping({"/api/v1/workspaces/{workspaceId}/overview", "/api/workspaces/{workspaceId}/overview"})
public class OrganizationOverviewController {
    private final OrganizationOverviewService service;

    @GetMapping
    public ApiResponse<Overview> overview(@PathVariable Long workspaceId, @RequestParam(required = false) Long departmentId) {
        return ApiResponse.ok(service.overview(AuthUtils.currentUserId(), workspaceId, departmentId));
    }
}
