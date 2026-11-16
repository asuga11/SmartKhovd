package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.AuthDtos.*;
import com.backend.dto.ErpCoreDtos.SwitchWorkspaceRequest;
import com.backend.dto.WorkspaceDtos.WorkspaceResponse;
import com.backend.security.AuthUtils;
import com.backend.service.AuthService;
import com.backend.service.TenantProfileService;
import com.backend.service.WorkspaceService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping({"/api/v1/auth", "/api/auth"})
@RequiredArgsConstructor
public class AuthController {

    private final AuthService service;
    private final WorkspaceService workspaces;
    private final TenantProfileService tenants;

    @PostMapping("/login")
    public ApiResponse<LoginRes> login(@Valid @RequestBody LoginReq req, HttpServletRequest http) {
        String ip = http.getRemoteAddr();
        String ua = http.getHeader("User-Agent");
        return ApiResponse.ok("Login successful", service.login(req, ip, ua));
    }

    @PostMapping("/register")
    public ApiResponse<LoginRes> register(@Valid @RequestBody RegisterReq req, HttpServletRequest http) {
        return ApiResponse.ok("Registration successful", service.register(req, http.getRemoteAddr(), http.getHeader("User-Agent")));
    }

    @PostMapping("/admin/login")
    public ApiResponse<LoginRes> adminLogin(@Valid @RequestBody LoginReq req, HttpServletRequest http) {
        req.setArea("ADMIN");
        return ApiResponse.ok(service.login(req, http.getRemoteAddr(), http.getHeader("User-Agent")));
    }

    @PostMapping("/erp/login")
    public ApiResponse<LoginRes> erpLogin(@Valid @RequestBody LoginReq req, HttpServletRequest http) {
        req.setArea("ERP");
        return ApiResponse.ok(service.login(req, http.getRemoteAddr(), http.getHeader("User-Agent")));
    }

    @PostMapping("/refresh")
    public ApiResponse<LoginRes> refresh(@Valid @RequestBody RefreshReq req, HttpServletRequest http) {
        String ip = http.getRemoteAddr();
        String ua = http.getHeader("User-Agent");
        return ApiResponse.ok(service.refresh(req.getRefreshToken(), ip, ua));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout() {
        service.logoutAll(AuthUtils.currentUserId());
        return ApiResponse.ok("Logged out", null);
    }

    @PostMapping("/logout-all")
    public ApiResponse<Void> logoutAll() {
        service.logoutAll(AuthUtils.currentUserId());
        return ApiResponse.ok("All sessions revoked", null);
    }

    @GetMapping("/me")
    public ApiResponse<UserInfo> me() {
        return ApiResponse.ok(service.me(AuthUtils.currentUserId()));
    }

    @PostMapping("/change-password")
    public ApiResponse<LoginRes> changePassword(@Valid @RequestBody ChangePasswordReq req, HttpServletRequest http) {
        return ApiResponse.ok("Нууц үг амжилттай солигдлоо.",
                service.changePassword(AuthUtils.currentUserId(), req, http.getRemoteAddr(), http.getHeader("User-Agent")));
    }

    @GetMapping("/workspaces")
    public ApiResponse<List<WorkspaceResponse>> workspaces() {
        return ApiResponse.ok(workspaces.listForUser(AuthUtils.currentUserId()));
    }

    @PostMapping("/switch-workspace")
    public ApiResponse<WorkspaceResponse> switchWorkspace(@Valid @RequestBody SwitchWorkspaceRequest request) {
        return ApiResponse.ok("Workspace selected",
                tenants.switchWorkspace(AuthUtils.currentUserId(), request.tenantId(), request.slug()));
    }
}
