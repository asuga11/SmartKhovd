package com.backend.repository;
import com.backend.entity.Job;
import com.backend.enums.JobStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface JobRepository extends JpaRepository<Job, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT j FROM Job j WHERE j.id=:id AND j.tenantId=:tenantId")
    Optional<Job> findForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "department")
    List<Job> findAllByTenantId(Long tenantId);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "department")
    List<Job> findAllByWorkPlanIdAndTenantIdOrderByDueDateAscIdAsc(Long workPlanId, Long tenantId);
    Optional<Job> findByIdAndTenantId(Long id, Long tenantId);
    Optional<Job> findByJobCodeAndTenantId(String jobCode, Long tenantId);
    Optional<Job> findFirstByRequestIdAndTenantId(Long requestId, Long tenantId);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "department")
    @Query("""
        SELECT j FROM Job j
        WHERE (:jobId IS NULL OR j.id = :jobId)
          AND j.tenantId = :tenantId
          AND (:jobCode IS NULL OR j.jobCode = :jobCode)
          AND (:departmentId IS NULL OR j.department.id = :departmentId)
          AND (:status IS NULL OR j.status = :status)
        ORDER BY j.isConfirmed ASC, j.createdAt DESC
    """)
    List<Job> search(@Param("jobId") Long jobId,
                     @Param("jobCode") String jobCode,
                     @Param("departmentId") Long departmentId,
                     @Param("status") JobStatus status,
                     @Param("tenantId") Long tenantId);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "department")
    @Query("SELECT j FROM Job j WHERE j.tenantId = :tenantId AND (j.createdBy = :userId OR j.assignedTo = :userId OR j.isPublic = true) AND j.createdAt BETWEEN :from AND :to ORDER BY j.isConfirmed ASC, j.createdAt DESC")
    List<Job> findMineByDate(@Param("userId") Long userId,
                             @Param("from") LocalDateTime from,
                             @Param("to") LocalDateTime to,
                             @Param("tenantId") Long tenantId);
}
