package com.backend.repository;
import com.backend.entity.ActivityLog;
import com.backend.enums.LogType;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {
    List<ActivityLog> findByJobIdAndTenantIdOrderByCreatedAtDesc(Long jobId, Long tenantId);
    List<ActivityLog> findByLogTypeAndTargetUserIdAndTenantIdOrderByCreatedAtDesc(LogType logType, Long targetUserId, Long tenantId);
    List<ActivityLog> findByRequestIdAndTenantIdOrderByCreatedAtAsc(Long requestId, Long tenantId);
    List<ActivityLog> findByTenantIdAndRequestIdInAndLogTypeOrderByCreatedAtAscIdAsc(Long tenantId, List<Long> requestIds, LogType logType);
}
