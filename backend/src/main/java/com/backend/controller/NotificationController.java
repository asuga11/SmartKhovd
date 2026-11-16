package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.security.AuthUtils;
import com.backend.service.NotificationService;
import com.backend.service.PushDeviceService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated() and !hasRole('ADMIN')")
@RequestMapping({"/api/v1/notifications", "/api/notifications"})
public class NotificationController {
    private final NotificationService service;
    private final PushDeviceService devices;
    public record PreferenceRequest(@NotNull Boolean remindersEnabled) {}
    public record DeviceRegistration(boolean registered) {}

    @PostMapping("/devices")
    public ApiResponse<DeviceRegistration> register(@Valid @RequestBody PushDeviceService.Registration registration) {
        devices.register(AuthUtils.currentUserId(), registration);
        return ApiResponse.ok(new DeviceRegistration(true));
    }

    @DeleteMapping("/devices/{installationId}")
    public ApiResponse<Void> unregister(@PathVariable String installationId) {
        devices.unregister(AuthUtils.currentUserId(), installationId);
        return ApiResponse.ok(null);
    }

    @GetMapping
    public ApiResponse<NotificationService.Inbox> inbox(@RequestParam(required=false) Long before,
            @RequestParam(defaultValue="30") int limit, @RequestParam(defaultValue="false") boolean unreadOnly) {
        return ApiResponse.ok(service.inbox(AuthUtils.currentUserId(), before, limit, unreadOnly));
    }
    @PatchMapping("/{id}/read")
    public ApiResponse<Void> read(@PathVariable Long id) { service.markRead(AuthUtils.currentUserId(), id); return ApiResponse.ok(null); }
    @PatchMapping("/read-all")
    public ApiResponse<Void> readAll() { service.markAllRead(AuthUtils.currentUserId()); return ApiResponse.ok(null); }
    @GetMapping("/preferences")
    public ApiResponse<NotificationService.Preferences> preferences() { return ApiResponse.ok(service.preferences(AuthUtils.currentUserId())); }
    @PutMapping("/preferences")
    public ApiResponse<NotificationService.Preferences> preferences(@Valid @RequestBody PreferenceRequest request) {
        return ApiResponse.ok(service.updatePreferences(AuthUtils.currentUserId(), request.remindersEnabled()));
    }
}
