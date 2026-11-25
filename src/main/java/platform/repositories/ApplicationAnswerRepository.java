package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.ApplicationAnswer;

import java.util.List;

public interface ApplicationAnswerRepository extends JpaRepository<ApplicationAnswer, Long> {
    List<ApplicationAnswer> findByApplicationIdOrderBySortOrderAsc(Long applicationId);
}