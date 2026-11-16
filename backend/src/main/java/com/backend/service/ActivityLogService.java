package com.backend.service;

import com.backend.dto.LogDtos;
import com.backend.entity.*;
import com.backend.enums.LogType;
import com.backend.repository.*;
import com.backend.security.TenantContextHolder;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ActivityLogService {

    private final ActivityLogRepository repo;
    private final UserRepository userRepo;
    private final JobRepository jobRepo;
    private final ObjectMapper json;

    public void logJobStatus(Long jobId, Long userId, String action,
                             String oldVal, String newVal, String note) {
        repo.save(ActivityLog.builder()
                .tenantId(TenantContextHolder.requireTenantId())
                .logType(LogType.JOB_STATUS).jobId(jobId).userId(userId)
                .action(action).oldValue(oldVal).newValue(newVal).comment(note)
                .build());
    }

    public void logRequestComment(Long requestId, Long userId, String comment) {
        repo.save(ActivityLog.builder()
                .tenantId(TenantContextHolder.requireTenantId())
                .logType(LogType.REQUEST_COMMENT).requestId(requestId).userId(userId)
                .action("COMMENT").comment(comment).build());
    }

    public void logJobComment(Long jobId, Long userId, String comment) {
        repo.save(ActivityLog.builder()
                .tenantId(TenantContextHolder.requireTenantId())
                .logType(LogType.JOB_COMMENT).jobId(jobId).userId(userId)
                .action("COMMENT").comment(comment).build());
    }

    public void logUserAudit(Long targetUserId, Long actorId, String action,
                             User oldObj, User newObj) {
        try {
            repo.save(ActivityLog.builder()
                    .tenantId(TenantContextHolder.requireTenantId())
                    .logType(LogType.USER_AUDIT).targetUserId(targetUserId).userId(actorId)
                    .action(action)
                    .oldData(snapshot(oldObj))
                    .newData(snapshot(newObj))
                    .build());
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("Could not serialize user audit", e);
        }
    }

    private String snapshot(User user) throws com.fasterxml.jackson.core.JsonProcessingException {
        if (user == null) return null;
        return json.writeValueAsString(new UserSnapshot(user.getId(), user.getUsername(), user.getFullName(),
                user.getRole(), user.getIsActive()));
    }

    private record UserSnapshot(Long id, String username, String fullName, com.backend.enums.Role role, Boolean isActive) {}

    public List<String> requestComments(Long requestId) {
        return repo.findByRequestIdAndTenantIdOrderByCreatedAtAsc(requestId, TenantContextHolder.requireTenantId())
                .stream().filter(log -> log.getLogType() == LogType.REQUEST_COMMENT).map(ActivityLog::getComment).toList();
    }

    public java.util.Map<Long, List<String>> commentsForRequests(List<Long> requestIds) {
        if (requestIds.isEmpty()) return java.util.Map.of();
        Long tenantId = TenantContextHolder.requireTenantId();
        java.util.Map<Long,List<String>> grouped = new java.util.HashMap<>();
        for (int i=0; i<requestIds.size(); i+=500) {
            var logs = repo.findByTenantIdAndRequestIdInAndLogTypeOrderByCreatedAtAscIdAsc(tenantId,
                    requestIds.subList(i, Math.min(i+500, requestIds.size())), LogType.REQUEST_COMMENT);
            for (var log : logs) grouped.computeIfAbsent(log.getRequestId(), ignored -> new java.util.ArrayList<>()).add(log.getComment());
        }
        return grouped;
    }

    public List<LogDtos.Res> byJob(Long jobId) {
        Long tenantId = TenantContextHolder.requireTenantId();
        return repo.findByJobIdAndTenantIdOrderByCreatedAtDesc(jobId, tenantId).stream().map(this::toRes).toList();
    }

    public List<LogDtos.Res> auditByUser(Long userId) {
        Long tenantId = TenantContextHolder.requireTenantId();
        return repo.findByLogTypeAndTargetUserIdAndTenantIdOrderByCreatedAtDesc(LogType.USER_AUDIT, userId, tenantId)
                .stream().map(this::toRes).toList();
    }

    private LogDtos.Res toRes(ActivityLog l) {
        User u = userRepo.findById(l.getUserId()).orElse(null);
        String code = l.getJobId() == null ? null :
                jobRepo.findByIdAndTenantId(l.getJobId(), TenantContextHolder.requireTenantId()).map(Job::getJobCode).orElse(null);
        return LogDtos.Res.builder()
                .id(l.getId()).logType(l.getLogType().name())
                .jobId(l.getJobId()).jobCode(code)
                .action(l.getAction())
                .oldValue(l.getOldValue()).newValue(l.getNewValue())
                .comment(l.getComment())
                .userId(l.getUserId()).userName(u == null ? null : u.getFullName())
                .createdAt(l.getCreatedAt())
                .build();
    }
}
