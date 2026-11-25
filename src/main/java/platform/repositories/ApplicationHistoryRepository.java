package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.ApplicationHistory;

import java.util.List;

public interface ApplicationHistoryRepository extends JpaRepository<ApplicationHistory, Long> {
    List<ApplicationHistory> findByApplicationIdOrderByCreatedAtAsc(Long applicationId);
    /** Tableau de bord du candidat : ses 5 derniers événements, toutes candidatures confondues. */
    List<ApplicationHistory> findTop5ByApplicationCandidateIdOrderByCreatedAtDescIdDesc(Long candidateId);
}
