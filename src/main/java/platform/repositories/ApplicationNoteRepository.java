package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.ApplicationNote;

import java.util.List;
import java.util.Optional;

public interface ApplicationNoteRepository extends JpaRepository<ApplicationNote, Long> {
    List<ApplicationNote> findByApplicationIdOrderByCreatedAtAsc(Long applicationId);
    Optional<ApplicationNote> findByIdAndApplicationId(Long id, Long applicationId);
}
