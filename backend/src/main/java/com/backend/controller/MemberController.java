package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.WorkspaceDtos.WorkspaceMemberResponse;
import com.backend.security.AuthUtils;
import com.backend.service.TenantProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/members")
@RequiredArgsConstructor
public class MemberController {
    private final TenantProfileService tenants;

    @GetMapping
    public ApiResponse<List<WorkspaceMemberResponse>> list() {
        return ApiResponse.ok(tenants.members(AuthUtils.currentUserId()));
    }
}
