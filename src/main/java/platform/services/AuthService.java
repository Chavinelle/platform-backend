package platform.services;

import platform.enums.AuditAction;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import platform.dto.request.LoginRequest;
import platform.dto.request.RegisterCandidateRequest;
import platform.dto.request.RegisterCompanyRequest;
import platform.dto.response.LoginResponse;
import platform.dto.response.RegisterResponse;
import platform.entities.CandidateProfile;
import platform.entities.Company;
import platform.entities.Role;
import platform.entities.User;
import platform.exception.ConflictException;
import platform.repositories.CandidateProfileRepository;
import platform.repositories.CompanyRepository;
import platform.repositories.RoleRepository;
import platform.repositories.UserRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import platform.enums.UserStatus;
import platform.security.JwtService;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final AuditService audit;
    private final RoleRepository roleRepository;
    private final CompanyRepository companyRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final VerificationService verificationService;
    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final int LOCK_MINUTES = 15;

    @Transactional
    public RegisterResponse registerCandidate(RegisterCandidateRequest req) {
        checkEmailAvailable(req.email());

        User user = new User();
        user.setTermsAcceptedAt(LocalDateTime.now());                // acceptTerms est vérifié par la validation
        user.setEmail(req.email().trim().toLowerCase());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setFirstName(req.firstName());
        user.setLastName(req.lastName());
        user.setRole(findRole("CANDIDAT"));
        userRepository.save(user);

        CandidateProfile profile = new CandidateProfile();
        profile.setUser(user);
        profile.setFirstName(req.firstName());
        profile.setLastName(req.lastName());
        candidateProfileRepository.save(profile);

        verificationService.sendEmailVerificationCode(user);

        return new RegisterResponse(user.getId(), user.getEmail(), "CANDIDAT",
                "Compte créé. Un e-mail de vérification vous sera envoyé.");
    }

    @Transactional
    public RegisterResponse registerCompany(RegisterCompanyRequest req) {
        checkEmailAvailable(req.email());

        Company company = new Company();
        company.setName(req.companyName());
        company.setSector(req.sector());
        company.setSize(req.size());
        company.setCountry(req.country());
        company.setWebsite(req.website());
        // statut EN_ATTENTE par défaut (RG4 : validation par le super admin)
        companyRepository.save(company);

        User user = new User();
        user.setTermsAcceptedAt(LocalDateTime.now());                // acceptTerms est vérifié par la validation
        user.setEmail(req.email().trim().toLowerCase());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setFirstName(req.firstName());
        user.setLastName(req.lastName());
        user.setRole(findRole("ADMIN_ENTREPRISE"));
        user.setCompany(company);
        userRepository.save(user);

        verificationService.sendEmailVerificationCode(user);

        return new RegisterResponse(user.getId(), user.getEmail(), "ADMIN_ENTREPRISE",
                "Entreprise enregistrée. Elle doit être validée par un administrateur avant de publier des offres.");
    }

    private void checkEmailAvailable(String email) {
        if (userRepository.existsByEmailIgnoreCase(email.trim())) {
            throw new ConflictException("Cette adresse e-mail est déjà utilisée");
        }
    }

    private Role findRole(String name) {
        return roleRepository.findByName(name)
                .orElseThrow(() -> new IllegalStateException("Rôle introuvable : " + name));
    }

    /** Connexion ; chaque tentative est journalisée (10.5), sans jamais conserver le mot de passe ni l'e-mail inconnu. */
    @Transactional(noRollbackFor = {BadCredentialsException.class, LockedException.class, DisabledException.class})
    public LoginResponse login(LoginRequest req) {
        String email = req.email().trim().toLowerCase();
        try {
            LoginResponse response = authenticate(email, req);
            User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
            audit.recordAs(user, AuditAction.CONNEXION, "USER", user.getId(),
                    user.getCompany() == null ? null : user.getCompany().getId(), null);
            return response;
        } catch (org.springframework.security.core.AuthenticationException e) {
            User user = userRepository.findByEmailIgnoreCase(email).orElse(null);
            audit.recordAs(user, AuditAction.CONNEXION_ECHEC, "USER", user == null ? null : user.getId(),
                    user == null || user.getCompany() == null ? null : user.getCompany().getId(),
                    user == null ? "Compte inconnu" : e.getMessage());
            throw e;
        }
    }

    private LoginResponse authenticate(String email, LoginRequest req) {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new BadCredentialsException("E-mail ou mot de passe incorrect"));

        // Compte verrouillé ?
        if (user.getLockedUntil() != null) {
            if (user.getLockedUntil().isAfter(LocalDateTime.now())) {
                throw new LockedException("Compte temporairement verrouillé. Réessayez plus tard.");
            }
            user.setLockedUntil(null);            // le verrouillage est expiré
            user.setFailedLoginAttempts(0);
        }

        if (user.getStatus() != UserStatus.ACTIF) {
            throw new DisabledException("Ce compte est désactivé ou suspendu");
        }

        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            registerFailedAttempt(user);
            throw new BadCredentialsException("E-mail ou mot de passe incorrect");
        }

        if (!user.isEmailVerified()) {
            throw new DisabledException("Adresse e-mail non vérifiée. Consultez votre boîte mail.");
        }

        // entreprise suspendue ou refusée par l'administrateur de la plateforme (10.1)
        if (user.getCompany() != null) {
            switch (user.getCompany().getStatus()) {
                case SUSPENDUE -> throw new DisabledException("Votre entreprise est suspendue. Contactez l'administrateur de la plateforme.");
                case REFUSEE -> throw new DisabledException("L'inscription de votre entreprise a été refusée.");
                default -> { }
            }
        }

        // Succès
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        return new LoginResponse(
                jwtService.generateToken(user), "Bearer", jwtService.getExpirationMs(),
                user.getId(), user.getEmail(), user.getFirstName(), user.getLastName(),
                user.getRole().getName());
    }

    private void registerFailedAttempt(User user) {
        int attempts = user.getFailedLoginAttempts() + 1;
        if (attempts >= MAX_FAILED_ATTEMPTS) {
            user.setLockedUntil(LocalDateTime.now().plusMinutes(LOCK_MINUTES));
            user.setFailedLoginAttempts(0);
        } else {
            user.setFailedLoginAttempts(attempts);
        }
        userRepository.save(user);
    }
}