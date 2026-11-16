package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.RequestDtos.*;
import com.backend.security.AuthUtils;
import com.backend.service.RequestService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping({"/api/v1/requests", "/api/requests"})
@RequiredArgsConstructor
public class RequestController {

    private final RequestService service;

    @GetMapping
    public ApiResponse<List<Res>> all() { return ApiResponse.ok(service.all()); }

    @GetMapping("/{id}")
    public ApiResponse<Res> byId(@PathVariable Long id) { return ApiResponse.ok(service.byId(id)); }

    // Supporter хүсэлт илгээх
    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPPORTER')")
    public ApiResponse<Res> create(@Valid @RequestBody CreateReq req) {
        return ApiResponse.ok(service.create(req, AuthUtils.currentUserId()));
    }

    // Director хүлээн авах
    @PatchMapping("/{id}/accept")
    @PreAuthorize("hasRole('ADMIN') or hasRole('DIRECTOR')")
    public ApiResponse<Res> accept(@PathVariable Long id, @Valid @RequestBody(required = false) AcceptReq request) {
        return ApiResponse.ok(service.accept(id, AuthUtils.currentUserId(), request));
    }

    @PatchMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN') or hasRole('DIRECTOR')")
    public ApiResponse<Res> reject(@PathVariable Long id) {
        return ApiResponse.ok(service.reject(id, AuthUtils.currentUserId()));
    }

    // Сэтгэгдэл
    @PostMapping("/{id}/comments")
    public ApiResponse<Void> comment(@PathVariable Long id,
                                     @Valid @RequestBody CommentReq req) {
        service.comment(id, req.getComment(), AuthUtils.currentUserId());
        return ApiResponse.ok("Comment added", null);
    }
}
