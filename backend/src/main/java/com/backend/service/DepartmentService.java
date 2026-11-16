package com.backend.service;

import com.backend.dto.DepartmentDtos.*;
import com.backend.entity.Department;
import com.backend.exception.ApiException;
import com.backend.repository.DepartmentRepository;
import com.backend.security.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DepartmentService {

    private final DepartmentRepository repo;

    public List<Res> all() {
        return repo.findAllByTenantId(TenantContextHolder.requireTenantId()).stream().map(this::toRes).toList();
    }

    public Res byId(Long id) {
        return toRes(repo.findByIdAndTenantId(id, TenantContextHolder.requireTenantId())
                .orElseThrow(() -> new ApiException(404, "Department not found")));
    }

    @Transactional
    public Res create(Req req) {
        Long tenantId = TenantContextHolder.requireTenantId();
        if (repo.existsByCodeAndTenantId(req.getCode(), tenantId))
            throw new ApiException(409, "Code exists");
        if (repo.findByNameAndTenantId(req.getName(), tenantId).isPresent())
            throw new ApiException(409, "Name exists");
        Department d = Department.builder()
                .tenantId(tenantId)
                .code(req.getCode()).name(req.getName())
                .description(req.getDescription())
                .isActive(req.getIsActive() == null || req.getIsActive())
                .build();
        return toRes(repo.save(d));
    }

    @Transactional
    public Res update(Long id, Req req) {
        Long tenantId = TenantContextHolder.requireTenantId();
        Department d = repo.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(404, "Department not found"));
        repo.findByCodeAndTenantId(req.getCode(), tenantId)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new ApiException(409, "Code exists");
                });
        repo.findByNameAndTenantId(req.getName(), tenantId).filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> { throw new ApiException(409, "Name exists"); });
        d.setCode(req.getCode());
        d.setName(req.getName());
        d.setDescription(req.getDescription());
        if (req.getIsActive() != null) d.setIsActive(req.getIsActive());
        Department saved = repo.save(d);
        return toRes(saved);
    }

    @Transactional
    public void delete(Long id) {
        Long tenantId = TenantContextHolder.requireTenantId();
        Department department = repo.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(404, "Department not found"));
        try {
            repo.delete(department);
            repo.flush();
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            throw new ApiException(409, "Ажил эсвэл хүсэлтэд ашиглаж буй ангиллыг устгах боломжгүй. Идэвхгүй болгож болно.");
        }
    }

    private Res toRes(Department d) {
        return Res.builder()
                .id(d.getId()).code(d.getCode()).name(d.getName())
                .description(d.getDescription()).isActive(d.getIsActive())
                .build();
    }

}
