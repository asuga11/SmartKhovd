package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.ErpCoreDtos.AuditLogResponse;
import com.backend.security.AuthUtils;
import com.backend.service.AuditLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/audit-logs")
@RequiredArgsConstructor
public class AuditLogController {
    private final AuditLogService audit;

    @GetMapping
    public ApiResponse<List<AuditLogResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(audit.list(AuthUtils.currentUserId(), page, size));
    }
}
