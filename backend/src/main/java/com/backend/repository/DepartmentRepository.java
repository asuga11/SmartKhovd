package com.backend.repository;
import com.backend.entity.Department;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface DepartmentRepository extends JpaRepository<Department, Long> {
    List<Department> findAllByTenantId(Long tenantId);
    Optional<Department> findByIdAndTenantId(Long id, Long tenantId);
    Optional<Department> findByCodeAndTenantId(String code, Long tenantId);
    boolean existsByCodeAndTenantId(String code, Long tenantId);
    Optional<Department> findByNameAndTenantId(String name, Long tenantId);
}
