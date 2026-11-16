package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.ErpCoreDtos.RoleResponse;
import com.backend.dto.ErpCoreDtos.UpdateRolePermissionsRequest;
import com.backend.security.AuthUtils;
import com.backend.service.RolePermissionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/roles")
@RequiredArgsConstructor
public class RoleController {
    private final RolePermissionService roles;

    @GetMapping
    public ApiResponse<List<RoleResponse>> list() {
        return ApiResponse.ok(roles.list(AuthUtils.currentUserId()));
    }

    @PutMapping("/{id}/permissions")
    public ApiResponse<RoleResponse> updatePermissions(@PathVariable Long id,
                                                       @Valid @RequestBody UpdateRolePermissionsRequest request) {
        return ApiResponse.ok("Permissions updated", roles.updatePermissions(AuthUtils.currentUserId(), id, request));
    }
}
