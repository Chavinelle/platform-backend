package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.CandidateProfile;

import java.util.Optional;


public interface CandidateProfileRepository extends JpaRepository<CandidateProfile, Long> {
    Optional<CandidateProfile> findByUserId(Long userId);
}