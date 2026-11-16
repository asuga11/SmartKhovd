package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.OrganizationDepartmentDtos.Request;
import com.backend.dto.OrganizationDepartmentDtos.Response;
import com.backend.security.AuthUtils;
import com.backend.service.OrganizationDepartmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping({"/api/v1/workspaces/{workspaceId}/departments", "/api/workspaces/{workspaceId}/departments"})
public class OrganizationDepartmentController {
    private final OrganizationDepartmentService service;
    private final com.backend.service.WorkspaceService workspaces;

    @GetMapping("/managers")
    public ApiResponse<List<com.backend.dto.WorkspaceDtos.WorkspaceMemberResponse>> managers(@PathVariable Long workspaceId) {
        return ApiResponse.ok(workspaces.listMembers(AuthUtils.currentUserId(), workspaceId));
    }

    @GetMapping
    public ApiResponse<List<Response>> list(@PathVariable Long workspaceId) {
        return ApiResponse.ok(service.list(AuthUtils.currentUserId(), workspaceId));
    }

    @PostMapping
    public ApiResponse<Response> create(@PathVariable Long workspaceId, @Valid @RequestBody Request request) {
        return ApiResponse.ok(service.create(AuthUtils.currentUserId(), workspaceId, request));
    }

    @PutMapping("/{id}")
    public ApiResponse<Response> update(@PathVariable Long workspaceId, @PathVariable Long id, @Valid @RequestBody Request request) {
        return ApiResponse.ok(service.update(AuthUtils.currentUserId(), workspaceId, id, request));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long workspaceId, @PathVariable Long id) {
        service.delete(AuthUtils.currentUserId(), workspaceId, id);
        return ApiResponse.ok("Хэлтэс устгалаа.", null);
    }
}
