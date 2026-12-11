package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.WorkPlanDtos;
import com.backend.security.AuthUtils;
import com.backend.service.WorkPlanService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping({"/api/v1/work-plans", "/api/work-plans"})
@RequiredArgsConstructor
public class WorkPlanController {
    private final WorkPlanService service;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','DIRECTOR','SUPPORTER')")
    public ApiResponse<List<WorkPlanDtos.Res>> list() { return ApiResponse.ok(service.list()); }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','DIRECTOR','SUPPORTER')")
    public ApiResponse<WorkPlanDtos.Res> create(@Valid @RequestBody WorkPlanDtos.CreateReq request) {
        return ApiResponse.ok(service.create(request, AuthUtils.currentUserId()));
    }
}
