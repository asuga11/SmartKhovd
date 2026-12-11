package com.backend.service;

import com.backend.dto.JobDtos;
import com.backend.dto.WorkPlanDtos;
import com.backend.entity.WorkPlan;
import com.backend.exception.ApiException;
import com.backend.repository.JobRepository;
import com.backend.repository.WorkPlanRepository;
import com.backend.security.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class WorkPlanService {
    private final WorkPlanRepository plans;
    private final JobRepository jobs;
    private final JobService jobService;

    public List<WorkPlanDtos.Res> list() {
        Long tenantId = TenantContextHolder.requireTenantId();
        return plans.findAllByTenantIdOrderByCreatedAtDesc(tenantId).stream().map(plan ->
                WorkPlanDtos.Res.builder().id(plan.getId()).title(plan.getTitle()).createdAt(plan.getCreatedAt())
                        .tasks(jobs.findAllByWorkPlanIdAndTenantIdOrderByDueDateAscIdAsc(plan.getId(), tenantId)
                                .stream().map(jobService::toRes).toList())
                        .build()).toList();
    }

    @Transactional
    public WorkPlanDtos.Res create(WorkPlanDtos.CreateReq request, Long actorId) {
        if (request.getTasks().stream().anyMatch(task -> task.getDepartmentId() != null && task.getDepartmentId() <= 0
                || task.getAssignedTo() != null && task.getAssignedTo() <= 0))
            throw new ApiException(400, "Ангилал, хариуцах хүний сонголт буруу байна.");
        Long tenantId = TenantContextHolder.requireTenantId();
        WorkPlan plan = plans.saveAndFlush(WorkPlan.builder().tenantId(tenantId)
                .title(request.getTitle().trim()).createdBy(actorId).build());
        List<JobDtos.Res> created = request.getTasks().stream().map(task -> {
            JobDtos.CreateReq job = JobDtos.CreateReq.builder().title(task.getTitle().trim())
                    .description(task.getDescription()).departmentId(task.getDepartmentId())
                    .assignedTo(task.getAssignedTo()).dueDate(task.getDueDate()).isImportant(task.getIsImportant())
                    .isPublic(false).build();
            return jobService.createPlanned(job, actorId, plan.getId(), Boolean.TRUE.equals(task.getIsImportant()));
        }).toList();
        return WorkPlanDtos.Res.builder().id(plan.getId()).title(plan.getTitle())
                .createdAt(plan.getCreatedAt()).tasks(created).build();
    }
}
