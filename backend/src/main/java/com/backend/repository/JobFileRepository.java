package com.backend.repository;
import com.backend.entity.JobFile;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface JobFileRepository extends JpaRepository<JobFile, Long> {
    List<JobFile> findByJobIdAndTenantId(Long jobId, Long tenantId);
    List<JobFile> findByRequestIdAndTenantId(Long requestId, Long tenantId);
    List<JobFile> findByTenantIdAndRequestIdInOrderByIdAsc(Long tenantId, List<Long> requestIds);
    Optional<JobFile> findByIdAndTenantId(Long id, Long tenantId);
}
