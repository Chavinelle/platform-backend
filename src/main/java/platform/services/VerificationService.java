package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.Branding;
import platform.entities.User;
import platform.entities.VerificationCode;
import platform.enums.CodePurpose;
import platform.exception.BusinessException;
import platform.repositories.UserRepository;
import platform.repositories.VerificationCodeRepository;

import java.security.SecureRandom;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class VerificationService {

    private final VerificationCodeRepository codeRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;

    @Value("${platform.auth.code-expiration-minutes:10}")
    private int expirationMinutes;

    @Value("${platform.auth.max-tentatives:5}")
    private int maxAttempts;

    private static final int RESEND_DELAY_SECONDS = 60;
    private static final String INVALID_CODE = "Code invalide ou expiré";
    private final SecureRandom random = new SecureRandom();

    // ---------- Vérification d'e-mail ----------

    @Transactional
    public void sendEmailVerificationCode(User user) {
        issueCode(user, CodePurpose.EMAIL_VERIFICATION,
                "Votre code de vérification " + Branding.NAME,
                "Votre code de vérification est : %s\nIl expire dans " + expirationMinutes + " minutes.\n\n" + Branding.SIGNATURE);
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public void verifyEmail(String email, String code) {
        User user = userRepository.findByEmailIgnoreCase(email.trim())
                .orElseThrow(() -> new BusinessException(INVALID_CODE));
        if (user.isEmailVerified()) return;

        checkAndConsumeCode(user, CodePurpose.EMAIL_VERIFICATION, code);
        user.setEmailVerified(true);
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public void resendEmailVerification(String email) {
        userRepository.findByEmailIgnoreCase(email.trim()).ifPresent(user -> {
            if (user.isEmailVerified()) return;
            checkResendDelay(user, CodePurpose.EMAIL_VERIFICATION);
            sendEmailVerificationCode(user);
        });
    }

    // ---------- Mot de passe oublié ----------

    @Transactional(noRollbackFor = BusinessException.class)
    public void sendPasswordResetCode(String email) {
        userRepository.findByEmailIgnoreCase(email.trim()).ifPresent(user -> {
            checkResendDelay(user, CodePurpose.PASSWORD_RESET);
            issueCode(user, CodePurpose.PASSWORD_RESET,
                    "Réinitialisation de votre mot de passe " + Branding.NAME,
                    "Votre code de réinitialisation est : %s\nIl expire dans " + expirationMinutes
                            + " minutes.\nSi vous n'êtes pas à l'origine de cette demande, ignorez ce message.\n\n" + Branding.SIGNATURE);
        });
        // Réponse identique que le compte existe ou non
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public void resetPassword(String email, String code, String newPassword) {
        User user = userRepository.findByEmailIgnoreCase(email.trim())
                .orElseThrow(() -> new BusinessException(INVALID_CODE));

        checkAndConsumeCode(user, CodePurpose.PASSWORD_RESET, code);

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        // les sessions ouvertes avec l'ancien mot de passe sont fermées (jetons émis avant cette date refusés)
        user.setPasswordChangedAt(java.time.LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
        // un reset réussi débloque aussi le compte
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        // posséder le code envoyé par e-mail prouve que l'adresse est la bonne
        user.setEmailVerified(true);
    }

    // ---------- Mécanique commune ----------

    private void issueCode(User user, CodePurpose purpose, String subject, String bodyTemplate) {
        codeRepository.findFirstByUserAndPurposeAndUsedFalseOrderByCreatedAtDesc(user, purpose)
                .ifPresent(old -> old.setUsed(true));

        String code = String.format("%06d", random.nextInt(1_000_000));

        VerificationCode vc = new VerificationCode();
        vc.setUser(user);
        vc.setPurpose(purpose);
        vc.setCodeHash(passwordEncoder.encode(code));
        vc.setExpiresAt(LocalDateTime.now().plusMinutes(expirationMinutes));
        codeRepository.save(vc);

        emailService.send(user.getEmail(), subject, String.format(bodyTemplate, code));
    }

    private void checkAndConsumeCode(User user, CodePurpose purpose, String code) {
        VerificationCode vc = codeRepository
                .findFirstByUserAndPurposeAndUsedFalseOrderByCreatedAtDesc(user, purpose)
                .orElseThrow(() -> new BusinessException(INVALID_CODE));

        if (vc.getExpiresAt().isBefore(LocalDateTime.now())) {
            vc.setUsed(true);
            throw new BusinessException(INVALID_CODE);
        }
        if (vc.getAttempts() >= maxAttempts) {
            vc.setUsed(true);
            throw new BusinessException("Trop de tentatives. Demandez un nouveau code.");
        }
        if (!passwordEncoder.matches(code, vc.getCodeHash())) {
            vc.setAttempts(vc.getAttempts() + 1);
            throw new BusinessException(INVALID_CODE);
        }
        vc.setUsed(true);
    }

    private void checkResendDelay(User user, CodePurpose purpose) {
        codeRepository.findFirstByUserAndPurposeAndUsedFalseOrderByCreatedAtDesc(user, purpose)
                .ifPresent(last -> {
                    if (last.getCreatedAt().plusSeconds(RESEND_DELAY_SECONDS).isAfter(LocalDateTime.now())) {
                        throw new BusinessException("Veuillez patienter avant de redemander un code");
                    }
                });
    }
}