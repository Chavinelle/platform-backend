package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.PipelineStage;

import java.util.List;
import java.util.Optional;

public interface PipelineStageRepository extends JpaRepository<PipelineStage, Long> {
    List<PipelineStage> findByCompanyIdAndJobIsNullOrderBySortOrderAsc(Long companyId);
    List<PipelineStage> findByJobIdOrderBySortOrderAsc(Long jobId);
    Optional<PipelineStage> findByIdAndJobId(Long id, Long jobId);
}
