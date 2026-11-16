package com.backend.controller;

import com.backend.dto.*;
import com.backend.security.AuthUtils;
import com.backend.service.UserService;
import com.backend.service.WorkspaceService;
import com.backend.service.ModuleCatalogService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.List;

@RestController
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping({"/api/v1/platform", "/api/platform"})
public class PlatformController {
    private final WorkspaceService workspaces;
    private final UserService users;
    private final JdbcTemplate jdbc;
    private final ModuleCatalogService modules;

    @GetMapping("/modules")
    public ApiResponse<List<ErpCoreDtos.ModuleResponse>> moduleCatalog() {
        return ApiResponse.ok(modules.platformCatalog(AuthUtils.currentUserId()));
    }

    @GetMapping("/workspaces/{workspaceId}/modules")
    public ApiResponse<List<ErpCoreDtos.ModuleResponse>> workspaceModules(@PathVariable Long workspaceId) {
        return ApiResponse.ok(modules.platformWorkspaceModules(AuthUtils.currentUserId(), workspaceId));
    }

    @PutMapping("/workspaces/{workspaceId}/modules/meetings")
    public ApiResponse<List<ErpCoreDtos.ModuleResponse>> setMeetingsEnabled(@PathVariable Long workspaceId,
            @Valid @RequestBody MeetingsModuleSetting setting) {
        return ApiResponse.ok(modules.setMeetingsEnabled(AuthUtils.currentUserId(), workspaceId, setting.enabled()));
    }

    public record MeetingsModuleSetting(@jakarta.validation.constraints.NotNull Boolean enabled) {}

    public record Overview(Long organizations, Long clubs, Long accounts) {}

    @GetMapping("/overview")
    public ApiResponse<Overview> overview() {
        return ApiResponse.ok(new Overview(
                jdbc.queryForObject("SELECT COUNT(*) FROM ten_tenants WHERE type='ORGANIZATION' AND status='ACTIVE'", Long.class),
                jdbc.queryForObject("SELECT COUNT(*) FROM ten_tenants WHERE type='CLUB' AND status='ACTIVE'", Long.class),
                jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE role<>'ADMIN' AND deleted_at IS NULL", Long.class)));
    }

    @GetMapping("/workspaces")
    public ApiResponse<List<WorkspaceDtos.WorkspaceResponse>> workspaces() { return ApiResponse.ok(workspaces.listForUser(AuthUtils.currentUserId())); }

    @DeleteMapping("/workspaces/{workspaceId}")
    public ApiResponse<Void> deleteWorkspace(@PathVariable Long workspaceId) {
        workspaces.delete(AuthUtils.currentUserId(), workspaceId);
        return ApiResponse.ok("Байгууллага, клубийг устгалаа.", null);
    }

    @PostMapping(value = "/workspaces", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<WorkspaceDtos.WorkspaceResponse> createWorkspace(@Valid @RequestPart("workspace") WorkspaceDtos.CreateWorkspaceRequest request,
                                                                      @RequestPart("logo") MultipartFile logo) throws IOException {
        return ApiResponse.ok(workspaces.create(AuthUtils.currentUserId(), request, logo));
    }

    @GetMapping("/users")
    public ApiResponse<List<UserDtos.Res>> users(@RequestHeader(value = "X-Workspace-ID", required = false) Long workspaceId) {
        return ApiResponse.ok(workspaceId == null ? users.directory(AuthUtils.currentUserId()) : users.all(AuthUtils.currentUserId()));
    }

    @PostMapping("/users")
    public ApiResponse<UserDtos.Res> createUser(@Valid @RequestBody UserDtos.CreateReq request) {
        return ApiResponse.ok("Хэрэглэгч үүсгэлээ.", users.create(request, AuthUtils.currentUserId()));
    }

    @PutMapping("/users/{userId}")
    public ApiResponse<UserDtos.Res> updateUser(@PathVariable Long userId, @Valid @RequestBody UserDtos.UpdateReq request) {
        return ApiResponse.ok("Хэрэглэгчийн мэдээлэл хадгаллаа.", users.updatePlatform(userId, request, AuthUtils.currentUserId()));
    }

    @DeleteMapping("/users/{userId}")
    public ApiResponse<Void> deleteUser(@PathVariable Long userId) {
        users.deletePlatform(userId, AuthUtils.currentUserId());
        return ApiResponse.ok("Хэрэглэгчийг устгалаа.", null);
    }

}
