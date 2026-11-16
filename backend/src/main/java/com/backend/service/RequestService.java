package com.backend.service;

import com.backend.dto.JobDtos;
import com.backend.dto.RequestDtos.*;
import com.backend.entity.*;
import com.backend.enums.RequestStatus;
import com.backend.exception.ApiException;
import com.backend.repository.*;
import com.backend.security.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RequestService {

    private final WorkRequestRepository repo;
    private final UserRepository userRepo;
    private final DepartmentRepository deptRepo;
    private final ActivityLogService logService;
    private final FileService fileService;
    private final JobService jobService;
    private final JobRepository jobRepo;
    private final ModuleCatalogService modules;
    private final NotificationService notifications;

    public List<Res> all() {
        List<WorkRequest> requests = repo.findAllByTenantId(TenantContextHolder.requireTenantId());
        if (requests.isEmpty()) return List.of();
        Set<Long> ids = new HashSet<>();
        requests.forEach(request -> { ids.add(request.getRequestedBy()); if (request.getAcceptedBy()!=null) ids.add(request.getAcceptedBy()); });
        List<Long> ordered = new ArrayList<>(ids);
        Map<Long, User> users = new HashMap<>();
        for (int i=0; i<ordered.size(); i+=500) userRepo.findAllById(ordered.subList(i, Math.min(i+500, ordered.size()))).forEach(user -> users.put(user.getId(),user));
        var requestIds = requests.stream().map(WorkRequest::getId).toList();
        var files = fileService.forRequests(requestIds);
        var comments = logService.commentsForRequests(requestIds);
        return requests.stream().map(request -> toRes(request, users.get(request.getRequestedBy()), users.get(request.getAcceptedBy()),
                files.getOrDefault(request.getId(), List.of()), comments.getOrDefault(request.getId(), List.of()))).toList();
    }

    public Res byId(Long id) {
        return toRes(repo.findByIdAndTenantId(id, TenantContextHolder.requireTenantId())
                .orElseThrow(() -> new ApiException(404, "Request not found")));
    }

    @Transactional
    public Res create(CreateReq req, Long actorId) {
        Long tenantId = TenantContextHolder.requireTenantId();
        String code = generateCode();
        Department d = req.getDepartmentId() == null ? null :
                deptRepo.findByIdAndTenantId(req.getDepartmentId(), tenantId)
                        .orElseThrow(() -> new ApiException(404, "Department not found"));
        WorkRequest r = WorkRequest.builder()
                .tenantId(tenantId)
                .requestCode(code).title(req.getTitle())
                .description(req.getDescription())
                .requestedBy(actorId).department(d)
                .status(RequestStatus.NEW)
                .build();
        WorkRequest saved = repo.save(r);
        notifications.requestCreated(saved);
        return toRes(saved);
    }

    @Transactional
    public Res accept(Long id, Long actorId) {
        return accept(id, actorId, null);
    }

    @Transactional
    public Res accept(Long id, Long actorId, AcceptReq input) {
        Long tenantId = TenantContextHolder.requireTenantId();
        WorkRequest r = repo.findForUpdate(id, tenantId)
                .orElseThrow(() -> new ApiException(404, "Not found"));
        if (r.getStatus() != RequestStatus.NEW) throw new ApiException(409, "Already processed");
        r.setStatus(RequestStatus.ACCEPTED);
        r.setAcceptedBy(actorId);
        r.setAcceptedAt(LocalDateTime.now());
        WorkRequest saved = repo.save(r);
        JobDtos.Res linkedJob = null;
        if (modules.enabledFeatureCodes(tenantId).contains("JOBS")) {
            Long assignee = input == null ? null : input.getAssignedTo();
            if (assignee != null) jobService.validateAssignee(assignee);
            var existing = jobRepo.findFirstByRequestIdAndTenantId(saved.getId(), tenantId);
            if (existing.isEmpty()) linkedJob = jobService.create(JobDtos.CreateReq.builder()
                    .title(saved.getTitle())
                    .description(input != null && input.getJobDescription() != null ? input.getJobDescription() : saved.getDescription())
                    .requestId(saved.getId())
                    .assignedTo(assignee).dueDate(input == null ? null : input.getDueDate())
                    .departmentId(saved.getDepartment() == null ? null : saved.getDepartment().getId())
                    .build(), actorId);
            else if (assignee != null && !assignee.equals(existing.get().getAssignedTo())) {
                linkedJob = jobService.assign(existing.get().getId(), assignee);
            } else linkedJob = jobService.toRes(existing.get());
        }
        notifications.requestDecided(saved);
        Res response = toRes(saved);
        response.setLinkedJob(linkedJob);
        return response;
    }

    @Transactional
    public Res reject(Long id, Long actorId) {
        WorkRequest r = repo.findForUpdate(id, TenantContextHolder.requireTenantId())
                .orElseThrow(() -> new ApiException(404, "Not found"));
        if (r.getStatus() != RequestStatus.NEW) throw new ApiException(409, "Already processed");
        r.setStatus(RequestStatus.REJECTED);
        r.setAcceptedBy(actorId);
        r.setAcceptedAt(LocalDateTime.now());
        WorkRequest saved = repo.save(r);
        notifications.requestDecided(saved);
        return toRes(saved);
    }

    @Transactional
    public void comment(Long requestId, String text, Long actorId) {
        repo.findByIdAndTenantId(requestId, TenantContextHolder.requireTenantId())
                .orElseThrow(() -> new ApiException(404, "Request not found"));
        logService.logRequestComment(requestId, actorId, text);
    }

    private String generateCode() {
        return "REQ-" + LocalDate.now().toString().replace("-", "")
                + "-" + UUID.randomUUID().toString().replace("-", "");
    }

    private Res toRes(WorkRequest r) {
        User reqBy = userRepo.findById(r.getRequestedBy()).orElse(null);
        User accBy = r.getAcceptedBy() == null ? null : userRepo.findById(r.getAcceptedBy()).orElse(null);
        return toRes(r, reqBy, accBy, fileService.listByRequest(r.getId()), logService.requestComments(r.getId()));
    }

    private Res toRes(WorkRequest r, User reqBy, User accBy, List<com.backend.dto.FileDtos.Res> files, List<String> comments) {
        return Res.builder()
                .id(r.getId()).requestCode(r.getRequestCode())
                .title(r.getTitle()).description(r.getDescription())
                .status(r.getStatus().name())
                .requestedById(r.getRequestedBy()).requestedByName(reqBy == null ? null : reqBy.getFullName())
                .acceptedById(r.getAcceptedBy()).acceptedByName(accBy == null ? null : accBy.getFullName())
                .departmentId(r.getDepartment() != null ? r.getDepartment().getId() : null)
                .departmentName(r.getDepartment() != null ? r.getDepartment().getName() : null)
                .acceptedAt(r.getAcceptedAt()).createdAt(r.getCreatedAt())
                .attachments(files)
                .comments(comments)
                .build();
    }
}
