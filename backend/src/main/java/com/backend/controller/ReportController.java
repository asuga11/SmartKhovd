package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.JobDtos;
import com.backend.dto.RequestDtos;
import com.backend.security.AuthUtils;
import com.backend.service.JobService;
import com.backend.service.RequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated() and !hasRole('ADMIN')")
@RequestMapping({"/api/v1/reports", "/api/reports"})
public class ReportController {
    private final JobService jobs;
    private final RequestService requests;
    private final com.backend.service.ModuleCatalogService modules;
    private final com.backend.service.ReportExportService exports;

    @GetMapping(value="/export", produces="text/csv")
    public org.springframework.http.ResponseEntity<byte[]> export(
            @org.springframework.web.bind.annotation.RequestParam(defaultValue="jobs") String type,
            @org.springframework.web.bind.annotation.RequestParam(required=false)
            @org.springframework.format.annotation.DateTimeFormat(iso=org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate from,
            @org.springframework.web.bind.annotation.RequestParam(required=false)
            @org.springframework.format.annotation.DateTimeFormat(iso=org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate to,
            @org.springframework.web.bind.annotation.RequestParam(required=false) String status) {
        var result = exports.export(AuthUtils.currentUserId(), type, from, to, status);
        return org.springframework.http.ResponseEntity.ok()
                .contentType(new org.springframework.http.MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
                .cacheControl(org.springframework.http.CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Disposition", org.springframework.http.ContentDisposition.attachment().filename(result.filename()).build().toString())
                .body(result.bytes());
    }

    public record Data(List<JobDtos.Res> jobs, List<RequestDtos.Res> requests) {}

    @GetMapping("/preview")
    public org.springframework.http.ResponseEntity<ApiResponse<com.backend.service.ReportExportService.Preview>> preview(
            @org.springframework.web.bind.annotation.RequestParam(defaultValue="jobs") String type,
            @org.springframework.web.bind.annotation.RequestParam(required=false)
            @org.springframework.format.annotation.DateTimeFormat(iso=org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate from,
            @org.springframework.web.bind.annotation.RequestParam(required=false)
            @org.springframework.format.annotation.DateTimeFormat(iso=org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate to,
            @org.springframework.web.bind.annotation.RequestParam(required=false) String status) {
        return org.springframework.http.ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                .body(ApiResponse.ok(exports.preview(AuthUtils.currentUserId(), type, from, to, status)));
    }

    @GetMapping("/data")
    public ApiResponse<Data> data() {
        boolean manager = SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .anyMatch(authority -> List.of("ROLE_DIRECTOR", "ROLE_SUPPORTER").contains(authority.getAuthority()));
        var enabled = modules.enabledFeatureCodes(com.backend.security.TenantContextHolder.requireTenantId());
        return ApiResponse.ok(new Data(enabled.contains("JOBS") ? (manager ? jobs.all() : jobs.myJobs(AuthUtils.currentUserId(), null, null)) : List.of(),
                enabled.contains("REQUESTS") ? requests.all() : List.of()));
    }
}
