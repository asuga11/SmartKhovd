package com.backend.repository;
import com.backend.entity.WorkRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface WorkRequestRepository extends JpaRepository<WorkRequest, Long> {
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "department")
    List<WorkRequest> findAllByTenantId(Long tenantId);
    Optional<WorkRequest> findByIdAndTenantId(Long id, Long tenantId);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT r FROM WorkRequest r WHERE r.id=:id AND r.tenantId=:tenantId")
    Optional<WorkRequest> findForUpdate(@org.springframework.data.repository.query.Param("id") Long id,
                                      @org.springframework.data.repository.query.Param("tenantId") Long tenantId);
}
