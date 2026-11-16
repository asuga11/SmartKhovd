package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.ErpCoreDtos.TenantDetailResponse;
import com.backend.security.AuthUtils;
import com.backend.service.TenantProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tenants")
@RequiredArgsConstructor
public class TenantController {
    private final TenantProfileService tenants;

    @GetMapping("/{slug}")
    public ApiResponse<TenantDetailResponse> bySlug(@PathVariable String slug) {
        return ApiResponse.ok(tenants.bySlug(AuthUtils.currentUserId(), slug));
    }
}
