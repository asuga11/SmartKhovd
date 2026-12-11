package com.backend.service;

import com.backend.dto.JobDtos.*;
import com.backend.entity.*;
import com.backend.enums.JobStatus;
import com.backend.exception.ApiException;
import com.backend.repository.*;
import com.backend.security.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JobService {

    private final JobRepository repo;
    private final UserRepository userRepo;
    private final DepartmentRepository deptRepo;
    private final ActivityLogService logService;
    private final WorkRequestRepository requestRepo;
    private final JdbcTemplate jdbc;
    private final WorkspaceService workspaces;
    private final NotificationService notifications;
    private final TenantAccessService access;
    private final ModuleCatalogService modules;

    public List<com.backend.dto.WorkspaceDtos.WorkspaceMemberResponse> assignees() {
        return workspaces.listActiveMembers(TenantContextHolder.requireTenantId());
    }

    public List<Res> all() {
        return toResponses(repo.findAllByTenantId(TenantContextHolder.requireTenantId()));
    }

    public Res byId(Long id) {
        return toRes(repo.findByIdAndTenantId(id, TenantContextHolder.requireTenantId())
                .orElseThrow(() -> new ApiException(404, "Job not found")));
    }

    public Res byCode(String code) {
        return toRes(repo.findByJobCodeAndTenantId(code, TenantContextHolder.requireTenantId())
                .orElseThrow(() -> new ApiException(404, "Job not found")));
    }

    public List<Res> search(Long id, String code, Long deptId, String status) {
        JobStatus normalizedStatus = status == null || status.isBlank()
                ? null : parseStatus(status);
        return toResponses(repo.search(id, code, deptId, normalizedStatus, TenantContextHolder.requireTenantId()));
    }

    public List<Res> myJobs(Long userId, LocalDate from, LocalDate to) {
        LocalDateTime f = from == null ? LocalDateTime.now().minusYears(10) : from.atStartOfDay();
        LocalDateTime t = to == null ? LocalDateTime.now().plusYears(10) : to.plusDays(1).atStartOfDay();
        return toResponses(repo.findMineByDate(userId, f, t, TenantContextHolder.requireTenantId()));
    }

    @Transactional
    public List<Res> createBulk(BulkCreateReq request, Long actorId) {
        Long tenantId = TenantContextHolder.requireTenantId();
        CreateReq job = request.job();
        var members = workspaces.listActiveMembers(tenantId);
        Set<Long> eligible = new HashSet<>();
        members.forEach(member -> eligible.add(member.userId()));
        Set<Long> selected = new LinkedHashSet<>();
        if (job.getAssignedTo() != null) selected.add(job.getAssignedTo());
        if (request.assignedUserIds() != null) selected.addAll(request.assignedUserIds());
        if (selected.stream().anyMatch(id -> !eligible.contains(id)))
            throw new ApiException(400, "Хариуцагчдыг өөрийн байгууллагын идэвхтэй гишүүдээс сонгоно уу.");

        Set<Long> departmentIds = new LinkedHashSet<>(request.assignedDepartmentIds() == null ? List.of() : request.assignedDepartmentIds());
        if (!departmentIds.isEmpty() && !modules.enabledFeatureCodes(tenantId).contains("DEPARTMENTS"))
            throw new ApiException(403, "WORKSPACE_FEATURE_DISABLED: DEPARTMENTS");
        for (Long departmentId : departmentIds) {
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM org_departments WHERE id=? AND tenant_id=? AND is_active=TRUE", Integer.class, departmentId, tenantId);
            if (count == null || count == 0) throw new ApiException(404, "Энэ байгууллагад идэвхтэй хэлтэс олдсонгүй.");
            var departmentMembers = members.stream().filter(member -> departmentId.equals(member.departmentId())).toList();
            if (departmentMembers.isEmpty()) throw new ApiException(400, "Сонгосон хэлтэст идэвхтэй гишүүн алга.");
            departmentMembers.forEach(member -> selected.add(member.userId()));
        }
        if (selected.isEmpty()) throw new ApiException(400, "Хариуцах хэлтэс эсвэл гишүүдээ сонгоно уу.");
        if (selected.size() > 500) throw new ApiException(400, "Нэг удаад 500 хүртэл гишүүнд ажил хариуцуулна.");
        if (selected.size() > 1 && job.getRequestId() != null)
            throw new ApiException(400, "Нэг хүсэлтээс нэг ажил үүсгэнэ. Бөөнөөр хариуцуулахад хүсэлтийн холбоосыг арилгана уу.");

        // One transaction, one job per distinct member: existing ownership and progress rules apply.
        List<Res> created = new ArrayList<>();
        for (Long userId : selected) {
            CreateReq individual = CreateReq.builder().title(job.getTitle()).description(job.getDescription())
                    .departmentId(job.getDepartmentId()).assignedTo(userId).requestId(job.getRequestId())
                    .isPublic(job.getIsPublic()).dueDate(job.getDueDate()).build();
            created.add(create(individual, actorId));
        }
        return created;
    }

    @Transactional
    public Res create(CreateReq req, Long actorId) {
        return create(req, actorId, null, Boolean.TRUE.equals(req.getIsImportant()));
    }

    @Transactional
    public Res createPlanned(CreateReq req, Long actorId, Long planId, boolean important) {
        return create(req, actorId, planId, important);
    }

    private Res create(CreateReq req, Long actorId, Long planId, boolean important) {
        Long tenantId = TenantContextHolder.requireTenantId();
        String code = generateJobCode();

        if (Boolean.TRUE.equals(req.getIsPublic()) && req.getAssignedTo() == null)
            throw new ApiException(400, "Бүх нийтийн ажилд нэг хариуцагч сонгоно уу.");

        validateAssignee(req.getAssignedTo());
        Department d = req.getDepartmentId() == null ? null :
                deptRepo.findByIdAndTenantId(req.getDepartmentId(), tenantId)
                        .orElseThrow(() -> new ApiException(404, "Department not found"));
        if (req.getRequestId() != null) {
            WorkRequest request = requestRepo.findForUpdate(req.getRequestId(), tenantId)
                    .orElseThrow(() -> new ApiException(404, "Request not found"));
            if (request.getStatus() == com.backend.enums.RequestStatus.REJECTED)
                throw new ApiException(409, "Cannot create a job for a rejected request");
            if (repo.findFirstByRequestIdAndTenantId(req.getRequestId(), tenantId).isPresent())
                throw new ApiException(409, "A job already exists for this request");
        }

        Job j = Job.builder()
                .tenantId(tenantId)
                .jobCode(code).requestId(req.getRequestId())
                .workPlanId(planId).planImportant(important)
                .title(req.getTitle()).description(req.getDescription())
                .createdBy(actorId).assignedTo(req.getAssignedTo())
                .isPublic(Boolean.TRUE.equals(req.getIsPublic()))
                .department(d).dueDate(req.getDueDate())
                .status(JobStatus.NEW).isConfirmed(false)
                .build();
        Job saved = repo.save(j);
        notifications.jobAssigned(saved);
        return toRes(saved);
    }

    @Transactional
    public Res assign(Long jobId, Long assigneeId) {
        Job job = repo.findForUpdate(jobId, TenantContextHolder.requireTenantId())
                .orElseThrow(() -> new ApiException(404, "Job not found"));
        if (job.getAcceptedAt() != null || job.getStatus() != JobStatus.NEW || Boolean.TRUE.equals(job.getIsConfirmed()))
            throw new ApiException(409, "Only a new, unaccepted job can be assigned");

        validateAssignee(assigneeId);
        boolean changed = !Objects.equals(job.getAssignedTo(), assigneeId);
        job.setAssignedTo(assigneeId);
        Job saved = repo.save(job);
        if (changed) notifications.jobAssigned(saved);
        return toRes(saved);
    }

    @Transactional
    public void comment(Long jobId, Long actorId, String comment) {
        Long tenantId = TenantContextHolder.requireTenantId();
        access.requireActiveMembership(actorId, tenantId);
        Job job = repo.findByIdAndTenantId(jobId, tenantId)
                .orElseThrow(() -> new ApiException(404, "Job not found"));
        if (!Boolean.TRUE.equals(job.getIsPublic()))
            throw new ApiException(403, "Зөвхөн бүх нийтийн ажилд сэтгэгдэл бичнэ.");
        if (comment == null || comment.isBlank() || comment.length() > 2000)
            throw new ApiException(400, "Сэтгэгдлээ 1–2000 тэмдэгтэд багтаана уу.");
        logService.logJobComment(jobId, actorId, comment.trim());
    }

    @Transactional
    public Res accept(Long jobId, Long actorId) {
        Job j = repo.findForUpdate(jobId, TenantContextHolder.requireTenantId()).orElseThrow(() -> new ApiException(404, "Job not found"));
        if (j.getAcceptedAt() != null || j.getStatus() != JobStatus.NEW) throw new ApiException(409, "Job is not available for acceptance");
        if (j.getAssignedTo() != null && !j.getAssignedTo().equals(actorId))
            throw new ApiException(403, "Job is assigned to another user");
        j.setAssignedTo(actorId);
        j.setAcceptedAt(LocalDateTime.now());
        if (j.getStatus() == JobStatus.NEW) j.setStatus(JobStatus.ACCEPTED);
        Job saved = repo.save(j);
        logService.logJobStatus(saved.getId(), actorId, "ACCEPTED", null, "ACCEPTED", null);
        return toRes(saved);
    }

    @Transactional
    public Res changeStatus(Long jobId, UpdateStatusReq req, Long actorId) {
        if (parseStatus(req.getStatus()) == JobStatus.CANCELLED) return cancel(jobId, actorId, req.getNote());
        Job j = repo.findForUpdate(jobId, TenantContextHolder.requireTenantId()).orElseThrow(() -> new ApiException(404, "Job not found"));
        if (!Objects.equals(j.getAssignedTo(), actorId))
            throw new ApiException(403, "Only the assigned user can change job status");
        if (j.getAcceptedAt() == null)
            throw new ApiException(409, "Accept the job before changing its status");
        if (Boolean.TRUE.equals(j.getIsConfirmed()))
            throw new ApiException(409, "Confirmed job cannot be changed");
        if (j.getStatus() == JobStatus.CANCELLED)
            throw new ApiException(409, "Цуцалсан ажлын төлөвийг өөрчлөх боломжгүй.");
        JobStatus old = j.getStatus();
        JobStatus next = parseStatus(req.getStatus());
        if (next == JobStatus.NEW || next == JobStatus.ACCEPTED)
            throw new ApiException(409, "Accepted job cannot return to an initial status");
        j.setStatus(next);
        Job saved = repo.save(j);
        logService.logJobStatus(saved.getId(), actorId, "STATUS_CHANGE",
                old.name(), next.name(), req.getNote());
        if (next == JobStatus.DONE && old != JobStatus.DONE) notifications.jobCompleted(saved);
        return toRes(saved);
    }

    @Transactional
    public Res cancel(Long jobId, Long actorId, String reason) {
        Long tenantId = TenantContextHolder.requireTenantId();
        String role = access.workRole(actorId, tenantId);
        if (!"DIRECTOR".equals(role) && !"SUPPORTER".equals(role))
            throw new ApiException(403, "Ажлыг зөвхөн удирдлага, нарийн бичиг цуцална.");
        if (reason == null || reason.isBlank() || reason.length() > 1000)
            throw new ApiException(400, "Цуцлах шалтгаанаа 1–1000 тэмдэгтэд багтаан оруулна уу.");
        Job job = repo.findForUpdate(jobId, tenantId).orElseThrow(() -> new ApiException(404, "Job not found"));
        if (Boolean.TRUE.equals(job.getIsConfirmed()) || job.getStatus() == JobStatus.DONE || job.getStatus() == JobStatus.CANCELLED)
            throw new ApiException(409, "Дууссан, баталгаажсан эсвэл цуцалсан ажлыг цуцлах боломжгүй.");
        JobStatus previous = job.getStatus();
        job.setStatus(JobStatus.CANCELLED);
        Job saved = repo.save(job);
        logService.logJobStatus(saved.getId(), actorId, "CANCELLED", previous.name(), "CANCELLED", reason.trim());
        notifications.jobCancelled(saved, reason.trim());
        return toRes(saved);
    }

    private JobStatus parseStatus(String value) {
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if ("COMPLETED".equals(normalized)) return JobStatus.DONE;
        try {
            return JobStatus.valueOf(normalized);
        } catch (IllegalArgumentException e) {
            throw new ApiException("Invalid job status. Allowed values: NEW, ACCEPTED, IN_PROGRESS, DONE, COMPLETED, CANCELLED");
        }
    }

    @Transactional
    public Res confirm(Long jobId, Long actorId) {
        Job j = repo.findForUpdate(jobId, TenantContextHolder.requireTenantId()).orElseThrow(() -> new ApiException(404, "Job not found"));
        if (Boolean.TRUE.equals(j.getIsConfirmed())) return toRes(j);
        if (j.getStatus() != JobStatus.DONE)
            throw new ApiException("Job must be DONE before confirming");
        j.setIsConfirmed(true);
        j.setConfirmedBy(actorId);
        j.setConfirmedAt(LocalDateTime.now());
        Job saved = repo.save(j);
        notifications.jobConfirmed(saved);
        return toRes(saved);
    }

    void validateAssignee(Long assigneeId) {
        if (assigneeId == null) return;
        User assignee = userRepo.findById(assigneeId)
                .orElseThrow(() -> new ApiException(404, "Assigned user not found"));
        if (!Boolean.TRUE.equals(assignee.getIsActive()))
            throw new ApiException("Cannot assign a job to an inactive user");
        Long tenantId = TenantContextHolder.requireTenantId();
        Integer memberCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM iam_memberships
                WHERE user_id=? AND tenant_id=? AND status='ACTIVE'
                  AND (expires_at IS NULL OR expires_at>=CURRENT_DATE)
                """, Integer.class, assigneeId, tenantId);
        if (memberCount == null || memberCount == 0)
            throw new ApiException(404, "Assigned user not found in selected organization");
    }

    private String generateJobCode() {
        return "JOB-" + LocalDate.now().toString().replace("-", "")
                + "-" + UUID.randomUUID().toString().replace("-", "");
    }

    public Res toRes(Job j) {
        User creator = j.getCreatedBy() == null ? null : userRepo.findById(j.getCreatedBy()).orElse(null);
        User assignee = j.getAssignedTo() == null ? null : userRepo.findById(j.getAssignedTo()).orElse(null);
        User confirmer = j.getConfirmedBy() == null ? null : userRepo.findById(j.getConfirmedBy()).orElse(null);

        return toRes(j, creator, assignee, confirmer);
    }

    private List<Res> toResponses(List<Job> jobs) {
        if (jobs.isEmpty()) return List.of();
        Set<Long> ids = new HashSet<>();
        for (Job job : jobs) {
            if (job.getCreatedBy() != null) ids.add(job.getCreatedBy());
            if (job.getAssignedTo() != null) ids.add(job.getAssignedTo());
            if (job.getConfirmedBy() != null) ids.add(job.getConfirmedBy());
        }
        Map<Long, User> users = new HashMap<>();
        // Bound the IN clause even while compatibility list endpoints remain available.
        List<Long> ordered = new ArrayList<>(ids);
        for (int start = 0; start < ordered.size(); start += 500) {
            userRepo.findAllById(ordered.subList(start, Math.min(start + 500, ordered.size())))
                    .forEach(user -> users.put(user.getId(), user));
        }
        return jobs.stream().map(job -> toRes(job, users.get(job.getCreatedBy()), users.get(job.getAssignedTo()), users.get(job.getConfirmedBy()))).toList();
    }

    private Res toRes(Job j, User creator, User assignee, User confirmer) {

        return Res.builder()
                .id(j.getId()).jobCode(j.getJobCode())
                .requestId(j.getRequestId())
                .title(j.getTitle()).description(j.getDescription())
                .status(j.getStatus().name()).isConfirmed(j.getIsConfirmed())
                .isPublic(Boolean.TRUE.equals(j.getIsPublic()))
                .dueDate(j.getDueDate())
                .acceptedAt(j.getAcceptedAt()).confirmedAt(j.getConfirmedAt())
                .createdAt(j.getCreatedAt()).updatedAt(j.getUpdatedAt())
                .createdById(j.getCreatedBy()).createdByName(creator == null ? null : creator.getFullName())
                .assignedToId(j.getAssignedTo()).assignedToName(assignee == null ? null : assignee.getFullName())
                .confirmedById(j.getConfirmedBy()).confirmedByName(confirmer == null ? null : confirmer.getFullName())
                .departmentId(j.getDepartment() != null ? j.getDepartment().getId() : null)
                .departmentCode(j.getDepartment() != null ? j.getDepartment().getCode() : null)
                .departmentName(j.getDepartment() != null ? j.getDepartment().getName() : null)
                .workPlanId(j.getWorkPlanId()).isImportant(Boolean.TRUE.equals(j.getPlanImportant()))
                .build();
    }
}
