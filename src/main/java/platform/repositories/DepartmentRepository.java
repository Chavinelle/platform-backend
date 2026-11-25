package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.Department;

import java.util.List;
import java.util.Optional;

public interface DepartmentRepository extends JpaRepository<Department, Long> {
    List<Department> findByCompanyIdOrderByNameAsc(Long companyId);
    Optional<Department> findByIdAndCompanyId(Long id, Long companyId);
    boolean existsByCompanyIdAndNameIgnoreCase(Long companyId, String name);
}
