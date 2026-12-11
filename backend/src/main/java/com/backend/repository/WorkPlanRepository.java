package com.backend.repository;

import com.backend.entity.WorkPlan;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface WorkPlanRepository extends JpaRepository<WorkPlan, Long> {
    List<WorkPlan> findAllByTenantIdOrderByCreatedAtDesc(Long tenantId);
}
