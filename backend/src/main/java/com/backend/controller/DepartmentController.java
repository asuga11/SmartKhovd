package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.DepartmentDtos.*;
import com.backend.service.DepartmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping({"/api/v1/departments", "/api/departments"})
@RequiredArgsConstructor
public class DepartmentController {

    private final DepartmentService service;

    @GetMapping
    public ApiResponse<List<Res>> all() { return ApiResponse.ok(service.all()); }

    @GetMapping("/{id}")
    public ApiResponse<Res> byId(@PathVariable Long id) { return ApiResponse.ok(service.byId(id)); }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('MODERATOR') or hasRole('DIRECTOR')")
    public ApiResponse<Res> create(@Valid @RequestBody Req req) { return ApiResponse.ok(service.create(req)); }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('MODERATOR') or hasRole('DIRECTOR')")
    public ApiResponse<Res> update(@PathVariable Long id, @Valid @RequestBody Req req) {
        return ApiResponse.ok(service.update(id, req));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('MODERATOR')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ApiResponse.ok("Deleted", null);
    }
}
