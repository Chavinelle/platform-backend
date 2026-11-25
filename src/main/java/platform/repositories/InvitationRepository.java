package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.Invitation;
import platform.enums.InvitationStatus;

import java.util.List;
import java.util.Optional;

public interface InvitationRepository extends JpaRepository<Invitation, Long> {
    Optional<Invitation> findByTokenHash(String tokenHash);
    List<Invitation> findByCompanyIdOrderByCreatedAtDesc(Long companyId);
    Optional<Invitation> findByIdAndCompanyId(Long id, Long companyId);
    Optional<Invitation> findFirstByCompanyIdAndEmailIgnoreCaseAndStatus(Long companyId, String email, InvitationStatus status);
}
