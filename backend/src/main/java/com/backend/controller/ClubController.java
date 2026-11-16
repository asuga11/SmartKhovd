package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.ErpCoreDtos.CreateClubRequest;
import com.backend.dto.WorkspaceDtos.WorkspaceResponse;
import com.backend.security.AuthUtils;
import com.backend.service.TenantProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/clubs")
@RequiredArgsConstructor
public class ClubController {
    private final TenantProfileService tenants;

    @PostMapping
    public ApiResponse<WorkspaceResponse> create(@Valid @RequestBody CreateClubRequest request) {
        return ApiResponse.ok("Club created", tenants.createClub(AuthUtils.currentUserId(), request));
    }
}
