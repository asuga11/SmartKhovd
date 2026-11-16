package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.UserDtos.*;
import com.backend.security.AuthUtils;
import com.backend.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping({"/api/v1/users", "/api/users"})
@RequiredArgsConstructor
public class UserController {

    private final UserService service;

    @GetMapping
    public ApiResponse<List<Res>> all() { return ApiResponse.ok(service.all(AuthUtils.currentUserId())); }

    @GetMapping("/{id}")
    public ApiResponse<Res> byId(@PathVariable Long id) { return ApiResponse.ok(service.byId(id, AuthUtils.currentUserId())); }

}
