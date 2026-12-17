package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.Branding;
import platform.dto.request.AcceptInvitationRequest;
import platform.dto.request.InviteMemberRequest;
import platform.dto.response.InvitationPreviewResponse;
import platform.dto.response.InvitationResponse;
import platform.dto.response.RegisterResponse;
import platform.entities.Company;
import platform.entities.Invitation;
import platform.entities.Role;
import platform.entities.User;
import platform.enums.CompanyStatus;
import platform.enums.InvitationStatus;
import platform.exception.BusinessException;
import platform.exception.ConflictException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.CompanyRepository;
import platform.repositories.InvitationRepository;
import platform.repositories.RoleRepository;
import platform.repositories.UserRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

@Service
@RequiredArgsConstructor
public class InvitationService {

    private static final String INVALID = "Invitation invalide ou expirée";

    private final InvitationRepository invitationRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final CompanyRepository companyRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;

    @Value("${platform.invitation.expiration-days:7}")
    private int expirationDays;

    @Value("${platform.frontend-url:http://localhost:4200}")
    private String frontendUrl;

    private final SecureRandom random = new SecureRandom();

    // ===================== Côté entreprise =====================

    @Transactional
    public InvitationResponse create(Long companyId, Long adminUserId, InviteMemberRequest req) {
        Company company = findCompany(companyId);
        ensureCompanyCanInvite(company);

        String email = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Cette adresse e-mail est déjà utilisée");
        }

        // une invitation encore valide bloque ; une invitation périmée est marquée comme telle
        invitationRepository.findFirstByCompanyIdAndEmailIgnoreCaseAndStatus(
                companyId, email, InvitationStatus.EN_ATTENTE).ifPresent(existing -> {
            if (existing.getExpiresAt().isAfter(LocalDateTime.now())) {
                throw new ConflictException("Une invitation est déjà en attente pour cette adresse");
            }
            existing.setStatus(InvitationStatus.EXPIREE);
            invitationRepository.saveAndFlush(existing);   // libère l'index "une seule invitation en attente"
        });

        Role role = roleRepository.findByName(req.role().name())
                .orElseThrow(() -> new IllegalStateException("Rôle introuvable : " + req.role()));

        String token = newToken();
        Invitation inv = new Invitation();
        inv.setCompany(company);
        inv.setEmail(email);
        inv.setRole(role);
        inv.setTokenHash(sha256(token));
        inv.setInvitedBy(userRepository.getReferenceById(adminUserId));
        inv.setExpiresAt(LocalDateTime.now().plusDays(expirationDays));
        invitationRepository.save(inv);

        sendEmail(inv, company, token);
        return toResponse(inv);
    }

    @Transactional(readOnly = true)
    public List<InvitationResponse> list(Long companyId) {
        return invitationRepository.findByCompanyIdOrderByCreatedAtDesc(companyId)
                .stream().map(InvitationService::toResponse).toList();
    }

    @Transactional
    public void cancel(Long companyId, Long id) {
        Invitation inv = findOwned(companyId, id);
        if (inv.getStatus() != InvitationStatus.EN_ATTENTE) {
            throw new BusinessException("Seule une invitation en attente peut être annulée");
        }
        inv.setStatus(InvitationStatus.ANNULEE);
    }

    @Transactional
    public InvitationResponse resend(Long companyId, Long id) {
        Invitation inv = findOwned(companyId, id);
        if (effectiveStatus(inv) != InvitationStatus.EN_ATTENTE) {
            throw new BusinessException("Seule une invitation en attente et non expirée peut être renvoyée. "
                    + "Créez une nouvelle invitation.");
        }
        String token = newToken();                       // l'ancien lien cesse de fonctionner
        inv.setTokenHash(sha256(token));
        inv.setExpiresAt(LocalDateTime.now().plusDays(expirationDays));
        sendEmail(inv, inv.getCompany(), token);
        return toResponse(inv);
    }

    // ===================== Côté public =====================

    @Transactional(readOnly = true)
    public InvitationPreviewResponse preview(String token) {
        Invitation inv = findValid(token);
        return new InvitationPreviewResponse(inv.getCompany().getName(), inv.getEmail(), inv.getRole().getName());
    }

    @Transactional
    public RegisterResponse accept(AcceptInvitationRequest req) {
        Invitation inv = findValid(req.token());

        if (userRepository.existsByEmailIgnoreCase(inv.getEmail())) {
            throw new ConflictException("Un compte existe déjà avec cette adresse e-mail");
        }

        User user = new User();
        user.setEmail(inv.getEmail());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setFirstName(req.firstName().trim());
        user.setLastName(req.lastName().trim());
        user.setRole(inv.getRole());
        user.setCompany(inv.getCompany());
        user.setEmailVerified(true);                     // le lien reçu par e-mail prouve que l'adresse est la bonne
        userRepository.save(user);

        inv.setStatus(InvitationStatus.ACCEPTEE);
        inv.setAcceptedAt(LocalDateTime.now());

        return new RegisterResponse(user.getId(), user.getEmail(), inv.getRole().getName(),
                "Compte créé. Vous pouvez vous connecter.");
    }

    // ===================== Outils =====================

    private Invitation findValid(String token) {
        Invitation inv = invitationRepository.findByTokenHash(sha256(token.trim()))
                .orElseThrow(() -> new ResourceNotFoundException(INVALID));
        if (effectiveStatus(inv) != InvitationStatus.EN_ATTENTE
                || inv.getCompany().getStatus() == CompanyStatus.REFUSEE
                || inv.getCompany().getStatus() == CompanyStatus.SUSPENDUE) {
            throw new ResourceNotFoundException(INVALID);
        }
        return inv;
    }

    private Invitation findOwned(Long companyId, Long id) {
        return invitationRepository.findByIdAndCompanyId(id, companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation introuvable"));
    }

    private Company findCompany(Long companyId) {
        return companyRepository.findById(companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Entreprise introuvable"));
    }

    private static void ensureCompanyCanInvite(Company company) {
        if (company.getStatus() == CompanyStatus.REFUSEE || company.getStatus() == CompanyStatus.SUSPENDUE) {
            throw new BusinessException("Votre entreprise ne peut pas inviter de collaborateurs pour le moment");
        }
    }

    private void sendEmail(Invitation inv, Company company, String token) {
        String link = frontendUrl + "/invitation?token=" + token;
        emailService.send(inv.getEmail(),
                "Invitation à rejoindre " + company.getName(),
                "Vous êtes invité(e) à rejoindre " + company.getName() + " sur " + Branding.NAME + " en tant que "
                        + inv.getRole().getName() + ".\n\nCréez votre compte avec ce lien :\n" + link
                        + "\n\nCe lien expire dans " + expirationDays + " jours.\n\n" + Branding.SIGNATURE);
    }

    /** Une invitation en attente dont la date est dépassée est considérée comme expirée. */
    private static InvitationStatus effectiveStatus(Invitation inv) {
        return inv.getStatus() == InvitationStatus.EN_ATTENTE && inv.getExpiresAt().isBefore(LocalDateTime.now())
                ? InvitationStatus.EXPIREE : inv.getStatus();
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static InvitationResponse toResponse(Invitation i) {
        User by = i.getInvitedBy();
        return new InvitationResponse(i.getId(), i.getEmail(), i.getRole().getName(), effectiveStatus(i),
                i.getExpiresAt(), i.getCreatedAt(), by.getFirstName() + " " + by.getLastName());
    }
}