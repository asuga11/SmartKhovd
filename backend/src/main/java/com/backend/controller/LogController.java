package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.LogDtos;
import com.backend.service.ActivityLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping({"/api/v1/logs", "/api/logs"})
@RequiredArgsConstructor
public class LogController {

    private final ActivityLogService service;

    @GetMapping("/job/{jobId}")
    public ApiResponse<List<LogDtos.Res>> byJob(@PathVariable Long jobId) {
        return ApiResponse.ok(service.byJob(jobId));
    }

    @GetMapping("/user/{userId}")
    public ApiResponse<List<LogDtos.Res>> byUser(@PathVariable Long userId) {
        return ApiResponse.ok(service.auditByUser(userId));
    }
}
