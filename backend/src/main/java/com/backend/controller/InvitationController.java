package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.ErpCoreDtos.AcceptInvitationRequest;
import com.backend.dto.ErpCoreDtos.CreateInvitationRequest;
import com.backend.dto.ErpCoreDtos.InvitationCreatedResponse;
import com.backend.dto.WorkspaceDtos.WorkspaceResponse;
import com.backend.security.AuthUtils;
import com.backend.service.InvitationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/invitations")
@RequiredArgsConstructor
public class InvitationController {
    private final InvitationService invitations;

    @PostMapping
    public ApiResponse<InvitationCreatedResponse> create(@Valid @RequestBody CreateInvitationRequest request) {
        return ApiResponse.ok("Invitation created", invitations.create(AuthUtils.currentUserId(), request));
    }

    @PostMapping("/accept")
    public ApiResponse<WorkspaceResponse> accept(@Valid @RequestBody AcceptInvitationRequest request) {
        return ApiResponse.ok("Invitation accepted", invitations.accept(AuthUtils.currentUserId(), request));
    }
}
