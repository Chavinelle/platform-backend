package platform.services;

import platform.configs.Branding;
import platform.enums.AuditAction;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import platform.configs.AppClock;
import platform.dto.request.CompanyDecisionRequest;
import platform.dto.response.AdminCompanyDetail;
import platform.dto.response.AdminCompanyItem;
import platform.dto.response.PageResponse;
import platform.entities.Company;
import platform.entities.User;
import platform.enums.CompanyStatus;
import platform.exception.BusinessException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.CompanyRepository;
import platform.repositories.JobRepository;
import platform.repositories.UserRepository;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Entreprises vues par le super administrateur (10.1) : liste, fiche, validation, refus, suspension (RG4).
 * <ul>
 *   <li>Transitions : en attente → validée ou refusée ; validée → suspendue ; suspendue ou refusée → validée.</li>
 *   <li>Refus et suspension exigent un motif, communiqué par e-mail aux administrateurs de l'entreprise.</li>
 *   <li>Une entreprise suspendue ou refusée : ses membres perdent l'accès, ses offres ne sont plus publiques.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class AdminCompanyService {

    private static final Map<CompanyStatus, Set<CompanyStatus>> TRANSITIONS = Map.of(
            CompanyStatus.EN_ATTENTE, EnumSet.of(CompanyStatus.VALIDEE, CompanyStatus.REFUSEE),
            CompanyStatus.VALIDEE, EnumSet.of(CompanyStatus.SUSPENDUE),
            CompanyStatus.SUSPENDUE, EnumSet.of(CompanyStatus.VALIDEE),
            CompanyStatus.REFUSEE, EnumSet.of(CompanyStatus.VALIDEE));

    private final CompanyRepository companyRepository;
    private final AuditService audit;
    private final UserRepository userRepository;
    private final JobRepository jobRepository;
    private final EmailService emailService;
    private final AppClock clock;

    @Value("${platform.frontend-url:http://localhost:4200}")
    private String frontendUrl;

    @Transactional(readOnly = true)
    public PageResponse<AdminCompanyItem> list(String q, CompanyStatus status, int page, int size) {
        Specification<Company> spec = (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> p = new ArrayList<>();
            if (status != null) p.add(cb.equal(root.get("status"), status));
            if (q != null && !q.isBlank()) {
                p.add(cb.like(cb.lower(root.get("name")), "%" + q.trim().toLowerCase().replace("%", "\\%").replace("_", "\\_") + "%", '\\'));
            }
            return cb.and(p.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };
        Page<Company> result = companyRepository.findAll(spec, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        return new PageResponse<>(result.getContent().stream().map(this::toItem).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public AdminCompanyDetail get(Long id) {
        Company c = find(id);
        List<AdminCompanyDetail.Member> members = userRepository.findByCompanyIdOrderByCreatedAtAsc(c.getId()).stream()
                .map(u -> new AdminCompanyDetail.Member(u.getId(), u.getFirstName() + " " + u.getLastName(), u.getEmail(),
                        u.getRole().getName(), u.getStatus(), u.isEmailVerified()))
                .toList();
        return new AdminCompanyDetail(toItem(c), c.getWebsite(), c.getSize(), c.getDescription(), members);
    }

    @Transactional
    public AdminCompanyDetail decide(Long id, CompanyDecisionRequest req) {
        Company c = find(id);
        CompanyStatus to = req.status();
        if (c.getStatus() == to) {
            throw new BusinessException("L'entreprise a déjà ce statut");
        }
        if (!TRANSITIONS.getOrDefault(c.getStatus(), Set.of()).contains(to)) {
            throw new BusinessException("Changement impossible : " + label(c.getStatus()) + " → " + label(to));
        }
        String reason = req.reason() == null || req.reason().isBlank() ? null : req.reason().trim();
        if ((to == CompanyStatus.REFUSEE || to == CompanyStatus.SUSPENDUE) && reason == null) {
            throw new BusinessException("Indiquez le motif : il sera communiqué à l'entreprise");
        }
        CompanyStatus from = c.getStatus();
        c.setStatus(to);
        c.setStatusReason(to == CompanyStatus.VALIDEE ? null : reason);
        c.setStatusChangedAt(clock.now());
        audit.record(AuditAction.ENTREPRISE_DECISION, "COMPANY", c.getId(), c.getId(),
                label(from) + " → " + label(to) + (reason == null ? "" : " : " + reason));
        notifyAdmins(c, from, to, reason);
        companyRepository.flush();
        return get(id);
    }

    // =================== Outils ===================

    private void notifyAdmins(Company c, CompanyStatus from, CompanyStatus to, String reason) {
        List<String> admins = userRepository.findByCompanyIdOrderByCreatedAtAsc(c.getId()).stream()
                .filter(u -> "ADMIN_ENTREPRISE".equals(u.getRole().getName()))
                .map(User::getEmail).toList();
        String subject;
        String text;
        switch (to) {
            case VALIDEE -> {
                subject = from == CompanyStatus.SUSPENDUE ? "Votre entreprise est de nouveau active" : "Votre entreprise est validée";
                text = (from == CompanyStatus.SUSPENDUE
                        ? "La suspension de « %s » est levée : votre équipe retrouve l'accès à la plateforme."
                        : "L'inscription de « %s » est validée : vous pouvez publier vos offres.").formatted(c.getName())
                        + "\n\nConnexion : " + frontendUrl + "/login";
            }
            case REFUSEE -> {
                subject = "Inscription de votre entreprise refusée";
                text = "L'inscription de « %s » n'a pas été acceptée.\n\nMotif : %s".formatted(c.getName(), reason);
            }
            default -> {
                subject = "Votre entreprise est suspendue";
                text = ("« %s » est suspendue : votre équipe n'a plus accès à la plateforme et vos offres ne sont plus "
                        + "visibles.\n\nMotif : %s").formatted(c.getName(), reason);
            }
        }
        String body = "Bonjour,\n\n" + text + "\n\n" + Branding.SIGNATURE;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                admins.forEach(to -> emailService.send(to, subject, body));
            }
        });
    }

    private AdminCompanyItem toItem(Company c) {
        List<User> members = userRepository.findByCompanyIdOrderByCreatedAtAsc(c.getId());
        User admin = members.stream().filter(u -> "ADMIN_ENTREPRISE".equals(u.getRole().getName())).findFirst().orElse(null);
        return new AdminCompanyItem(c.getId(), c.getName(), c.getSector(), c.getCountry(), c.getCity(), c.getStatus(),
                c.getStatusReason(), c.getStatusChangedAt(), c.getCreatedAt(),
                admin == null ? null : admin.getFirstName() + " " + admin.getLastName(),
                admin == null ? null : admin.getEmail(), members.size(), jobRepository.countByCompanyId(c.getId()));
    }

    private Company find(Long id) {
        return companyRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Entreprise introuvable"));
    }

    private static String label(CompanyStatus s) {
        return switch (s) {
            case EN_ATTENTE -> "en attente";
            case VALIDEE -> "validée";
            case REFUSEE -> "refusée";
            case SUSPENDUE -> "suspendue";
        };
    }
}
