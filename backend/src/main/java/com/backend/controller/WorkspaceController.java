package com.backend.controller;

import com.backend.dto.ApiResponse;
import com.backend.dto.WorkspaceDtos.CreateWorkspaceRequest;
import com.backend.dto.WorkspaceDtos.WorkspaceResponse;
import com.backend.dto.WorkspaceDtos.AddWorkspaceMemberRequest;
import com.backend.dto.WorkspaceDtos.UpdateWorkspaceMemberRequest;
import com.backend.dto.WorkspaceDtos.WorkspaceMemberResponse;
import com.backend.security.AuthUtils;
import com.backend.service.WorkspaceService;
import com.backend.service.WorkspaceMemberService;
import com.backend.dto.WorkspaceDtos.CreateWorkspaceMemberRequest;
import com.backend.dto.WorkspaceDtos.MemberProfileRequest;
import com.backend.dto.WorkspaceDtos.MemberProfileResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.*;
import java.io.IOException;

import java.util.List;

@RestController
@RequestMapping({"/api/v1/workspaces", "/api/workspaces"})
@RequiredArgsConstructor
public class WorkspaceController {
    private final WorkspaceService service;
    private final WorkspaceMemberService memberService;

    @GetMapping
    public ApiResponse<List<WorkspaceResponse>> listMine() {
        return ApiResponse.ok(service.listForUser(AuthUtils.currentUserId()));
    }

    @GetMapping("/directory")
    public ApiResponse<List<WorkspaceResponse>> directory() {
        return ApiResponse.ok(service.listDirectory(AuthUtils.currentUserId()));
    }

    @PostMapping("/{workspaceId}/switch")
    public ApiResponse<WorkspaceResponse> switchWorkspace(@PathVariable Long workspaceId) {
        return ApiResponse.ok("Workspace selected", service.switchTo(AuthUtils.currentUserId(), workspaceId));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<WorkspaceResponse> create(@Valid @RequestPart("workspace") CreateWorkspaceRequest request,
                                                  @RequestPart("logo") MultipartFile logo) throws IOException {
        return ApiResponse.ok("Workspace created", service.create(AuthUtils.currentUserId(), request, logo));
    }

    @GetMapping(value = "/logos/{fileName}")
    public ResponseEntity<ByteArrayResource> logo(@PathVariable String fileName) throws IOException {
        byte[] bytes = service.readLogo(fileName);
        String type = fileName.endsWith(".png") ? "image/png" : fileName.endsWith(".webp") ? "image/webp" : fileName.endsWith(".gif") ? "image/gif" : "image/jpeg";
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(type)).cacheControl(CacheControl.noCache()).body(new ByteArrayResource(bytes));
    }

    @GetMapping("/{workspaceId}/members")
    public ApiResponse<List<WorkspaceMemberResponse>> members(@PathVariable Long workspaceId) {
        return ApiResponse.ok(service.listMembers(AuthUtils.currentUserId(), workspaceId));
    }

    @PostMapping("/{workspaceId}/members")
    public ApiResponse<WorkspaceMemberResponse> addMember(@PathVariable Long workspaceId,
                                                           @Valid @RequestBody AddWorkspaceMemberRequest request) {
        return ApiResponse.ok("Member added", service.addMember(AuthUtils.currentUserId(), workspaceId,
                request.email(), request.role(), request.expiresAt()));
    }

    @PostMapping("/{workspaceId}/members/new")
    public ApiResponse<WorkspaceMemberResponse> createMember(@PathVariable Long workspaceId,
            @Valid @RequestBody CreateWorkspaceMemberRequest request) {
        return ApiResponse.ok("Member created", memberService.create(AuthUtils.currentUserId(), workspaceId, request));
    }

    @GetMapping("/{workspaceId}/members/profiles")
    public ApiResponse<List<MemberProfileResponse>> profiles(@PathVariable Long workspaceId) {
        return ApiResponse.ok(memberService.profiles(AuthUtils.currentUserId(), workspaceId));
    }

    @GetMapping("/{workspaceId}/members/me/employment")
    public ApiResponse<com.backend.dto.WorkspaceDtos.EmploymentResponse> employment(@PathVariable Long workspaceId) {
        return ApiResponse.ok(memberService.employment(AuthUtils.currentUserId(), workspaceId));
    }

    @PutMapping("/{workspaceId}/members/{memberUserId}/profile")
    public ApiResponse<MemberProfileResponse> updateProfile(@PathVariable Long workspaceId, @PathVariable Long memberUserId,
            @Valid @RequestBody MemberProfileRequest request) {
        return ApiResponse.ok(memberService.updateProfile(AuthUtils.currentUserId(), workspaceId, memberUserId, request));
    }

    @PutMapping("/{workspaceId}/members/{memberUserId}")
    public ApiResponse<WorkspaceMemberResponse> updateMember(@PathVariable Long workspaceId,
                                                              @PathVariable Long memberUserId,
                                                              @Valid @RequestBody UpdateWorkspaceMemberRequest request) {
        return ApiResponse.ok("Member updated", service.updateMember(AuthUtils.currentUserId(), workspaceId, memberUserId,
                request.role(), request.expiresAt()));
    }

    @DeleteMapping("/{workspaceId}/members/{memberUserId}")
    public ApiResponse<Void> removeMember(@PathVariable Long workspaceId, @PathVariable Long memberUserId) {
        service.removeMember(AuthUtils.currentUserId(), workspaceId, memberUserId);
        return ApiResponse.ok("Member removed", null);
    }
}
