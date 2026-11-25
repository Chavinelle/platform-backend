package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.User;
import platform.entities.VerificationCode;
import platform.enums.CodePurpose;

import java.util.Optional;

public interface VerificationCodeRepository extends JpaRepository<VerificationCode, Long> {
    Optional<VerificationCode> findFirstByUserAndPurposeAndUsedFalseOrderByCreatedAtDesc(
            User user, CodePurpose purpose);
}