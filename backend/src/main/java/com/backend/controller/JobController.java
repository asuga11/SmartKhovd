package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.JobDtos.*;
import com.backend.security.AuthUtils;
import com.backend.service.JobService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping({"/api/v1/jobs", "/api/jobs"})
@RequiredArgsConstructor
public class JobController {

    private final JobService service;

    @GetMapping
    public ApiResponse<List<Res>> all() { return ApiResponse.ok(service.all()); }

    @GetMapping("/assignees")
    @PreAuthorize("hasAnyRole('ADMIN','DIRECTOR','SUPPORTER')")
    public ApiResponse<List<com.backend.dto.WorkspaceDtos.WorkspaceMemberResponse>> assignees() {
        return ApiResponse.ok(service.assignees());
    }

    @GetMapping("/{id}")
    public ApiResponse<Res> byId(@PathVariable Long id) { return ApiResponse.ok(service.byId(id)); }

    @GetMapping("/by-code/{code}")
    public ApiResponse<Res> byCode(@PathVariable String code) { return ApiResponse.ok(service.byCode(code)); }

    // Хослуулсан хайлт
    @GetMapping("/search")
    public ApiResponse<List<Res>> search(
            @RequestParam(required = false) Long id,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(service.search(id, code, departmentId, status));
    }

    // Миний ажлууд (огноогоор)
    @GetMapping("/my")
    public ApiResponse<List<Res>> my(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(service.myJobs(AuthUtils.currentUserId(), from, to));
    }

    // Админ, захирал болон нарийн бичиг ажил үүсгэх
    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('DIRECTOR') or hasRole('SUPPORTER')")
    public ApiResponse<Res> create(@Valid @RequestBody CreateReq req) {
        return ApiResponse.ok(service.create(req, AuthUtils.currentUserId()));
    }

    @PostMapping("/bulk")
    @PreAuthorize("hasAnyRole('ADMIN','DIRECTOR','SUPPORTER')")
    public ApiResponse<List<Res>> createBulk(@Valid @RequestBody BulkCreateReq req) {
        return ApiResponse.ok(service.createBulk(req, AuthUtils.currentUserId()));
    }

    @PatchMapping("/{id}/assign")
    @PreAuthorize("hasRole('ADMIN') or hasRole('DIRECTOR') or hasRole('SUPPORTER')")
    public ApiResponse<Res> assign(@PathVariable Long id, @Valid @RequestBody AssignReq req) {
        return ApiResponse.ok(service.assign(id, req.getAssignedTo()));
    }

    @PostMapping("/{id}/comments")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Boolean> comment(@PathVariable Long id, @Valid @RequestBody CommentReq req) {
        service.comment(id, AuthUtils.currentUserId(), req.getComment());
        return ApiResponse.ok(true);
    }

    // Worker/Supporter ажил хүлээн авах
    @PatchMapping("/{id}/accept")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Res> accept(@PathVariable Long id) {
        return ApiResponse.ok(service.accept(id, AuthUtils.currentUserId()));
    }

    // Worker/Supporter статус солих
    @PatchMapping("/{id}/status")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Res> changeStatus(@PathVariable Long id,
                                         @Valid @RequestBody UpdateStatusReq req) {
        return ApiResponse.ok(service.changeStatus(id, req, AuthUtils.currentUserId()));
    }

    // Director баталгаажуулах
    @PatchMapping("/{id}/confirm")
    @PreAuthorize("hasRole('ADMIN') or hasRole('DIRECTOR')")
    public ApiResponse<Res> confirm(@PathVariable Long id) {
        return ApiResponse.ok(service.confirm(id, AuthUtils.currentUserId()));
    }

    @PatchMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('DIRECTOR','SUPPORTER')")
    public ApiResponse<Res> cancel(@PathVariable Long id, @Valid @RequestBody CancelReq req) {
        return ApiResponse.ok(service.cancel(id, AuthUtils.currentUserId(), req.getReason()));
    }

}
