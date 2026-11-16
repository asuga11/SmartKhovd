package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.ErpCoreDtos.ModuleResponse;
import com.backend.security.AuthUtils;
import com.backend.service.ModuleCatalogService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/modules")
@RequiredArgsConstructor
public class ModuleController {
    private final ModuleCatalogService modules;

    @GetMapping
    public ApiResponse<List<ModuleResponse>> list() {
        return ApiResponse.ok(modules.list(AuthUtils.currentUserId()));
    }
}
