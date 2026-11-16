package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.ErpCoreDtos.DashboardOverviewResponse;
import com.backend.security.AuthUtils;
import com.backend.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
public class DashboardController {
    private final DashboardService dashboard;

    @GetMapping("/overview")
    public ApiResponse<DashboardOverviewResponse> overview() {
        return ApiResponse.ok(dashboard.overview(AuthUtils.currentUserId()));
    }
}
