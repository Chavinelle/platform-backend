package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.Evaluation;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface EvaluationRepository extends JpaRepository<Evaluation, Long> {
    List<Evaluation> findByApplicationIdOrderByCreatedAtAsc(Long applicationId);
    Optional<Evaluation> findByIdAndApplicationId(Long id, Long applicationId);
    boolean existsByTemplateId(Long templateId);
    List<Evaluation> findByEvaluatorIdAndApplicationIdIn(Long evaluatorId, Collection<Long> applicationIds);
    List<Evaluation> findByApplicationIdInOrderByCreatedAtAsc(Collection<Long> applicationIds);
}
