package com.backend.service;

import com.backend.dto.ErpCoreDtos.CreateClubRequest;
import com.backend.dto.ErpCoreDtos.CreateOrganizationRequest;
import com.backend.dto.ErpCoreDtos.TenantDetailResponse;
import com.backend.dto.WorkspaceDtos.CreateWorkspaceRequest;
import com.backend.dto.WorkspaceDtos.WorkspaceMemberResponse;
import com.backend.dto.WorkspaceDtos.WorkspaceResponse;
import com.backend.exception.ApiException;
import com.backend.security.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class TenantProfileService {
    private final WorkspaceService workspaces;
    private final TenantAccessService access;
    private final AuditLogService audit;
    private final ModuleCatalogService modules;

    public TenantDetailResponse bySlug(Long userId, String slug) {
        WorkspaceResponse workspace = workspaces.findBySlug(userId, slug);
        return new TenantDetailResponse(workspace.id(), workspace.publicId(), workspace.name(), workspace.slug(),
                workspace.type(), workspace.parentTenantId(), "ACTIVE", workspace.role(), workspace.logoUrl());
    }

    public List<WorkspaceMemberResponse> members(Long actorId) {
        Long tenantId = TenantContextHolder.requireTenantId();
        access.requirePermission(actorId, tenantId, "membership.read");
        return workspaces.listActiveMembers(tenantId);
    }

    @Transactional
    public WorkspaceResponse createOrganization(Long userId, CreateOrganizationRequest request) {
        WorkspaceResponse created = workspaces.createWithoutLogo(userId,
                new CreateWorkspaceRequest(request.name(), "ORGANIZATION", request.slug(), null));
        workspaces.updateOrganizationProfile(created.id(), request.registrationNumber(), request.industry(),
                request.address(), request.phone());
        modules.enableCoreModules(created.id());
        audit.record(created.id(), userId, "TENANT_CREATED", "organization", String.valueOf(created.id()), created.slug());
        return created;
    }

    @Transactional
    public WorkspaceResponse createClub(Long userId, CreateClubRequest request) {
        WorkspaceResponse created = workspaces.createWithoutLogo(userId,
                new CreateWorkspaceRequest(request.name(), "CLUB", request.slug(), null));
        workspaces.updateClubProfile(created.id(), request.category(), request.description(), userId);
        modules.enableCoreModules(created.id());
        audit.record(created.id(), userId, "TENANT_CREATED", "club", String.valueOf(created.id()), created.slug());
        return created;
    }

    public WorkspaceResponse switchWorkspace(Long userId, Long tenantId, String slug) {
        Long id = tenantId;
        if (id == null && slug != null && !slug.isBlank()) {
            id = workspaces.findBySlug(userId, slug).id();
        }
        if (id == null) throw new ApiException(400, "TENANT_ID_OR_SLUG_REQUIRED");
        WorkspaceResponse switched = workspaces.switchTo(userId, id);
        audit.record(switched.id(), userId, "WORKSPACE_SWITCHED", "tenant", String.valueOf(switched.id()), switched.slug());
        return switched;
    }
}
