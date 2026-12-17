package platform.services;

import platform.configs.Branding;
import platform.enums.AuditAction;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import platform.dto.request.UserStatusRequest;
import platform.dto.response.AdminUserItem;
import platform.dto.response.PageResponse;
import platform.entities.Company;
import platform.entities.User;
import platform.enums.UserStatus;
import platform.exception.BusinessException;
import platform.exception.ForbiddenActionException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.UserRepository;

import java.util.ArrayList;
import java.util.List;

/**
 * Comptes vus par le super administrateur (10.2) : liste, suspension, réactivation, fermeture.
 * <ul>
 *   <li>Un compte suspendu ou fermé ne peut plus se connecter, et sa session en cours est refusée dès la requête suivante.</li>
 *   <li>Interdit : agir sur son propre compte, retirer le dernier super administrateur actif, ou le dernier
 *       administrateur actif d'une entreprise (suspendre plutôt l'entreprise).</li>
 *   <li>La suppression des données (droit à l'effacement) est traitée à part (11.8) : ici, on ferme le compte.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final UserRepository userRepository;
    private final AuditService audit;
    private final EmailService emailService;

    @Transactional(readOnly = true)
    public PageResponse<AdminUserItem> list(String q, String role, UserStatus status, int page, int size) {
        Specification<User> spec = (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> p = new ArrayList<>();
            if (status != null) p.add(cb.equal(root.get("status"), status));
            if (role != null && !role.isBlank()) p.add(cb.equal(root.get("role").get("name"), role));
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim().toLowerCase().replace("%", "\\%").replace("_", "\\_") + "%";
                p.add(cb.or(cb.like(cb.lower(root.get("email")), like, '\\'),
                        cb.like(cb.lower(root.get("firstName")), like, '\\'),
                        cb.like(cb.lower(root.get("lastName")), like, '\\')));
            }
            return cb.and(p.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };
        Page<User> result = userRepository.findAll(spec, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        return new PageResponse<>(result.getContent().stream().map(AdminUserService::toItem).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional
    public AdminUserItem changeStatus(Long actorId, Long userId, UserStatusRequest req) {
        if (actorId.equals(userId)) {
            throw new ForbiddenActionException("Vous ne pouvez pas modifier votre propre compte");
        }
        User u = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("Compte introuvable"));
        UserStatus to = req.status();
        if (u.getErasedAt() != null) {
            throw new BusinessException("Les données de ce compte ont été effacées : il ne peut plus être modifié");
        }
        if (u.getStatus() == to) {
            throw new BusinessException("Le compte a déjà ce statut");
        }
        String role = u.getRole().getName();
        if (to != UserStatus.ACTIF && u.getStatus() == UserStatus.ACTIF) {
            if ("SUPER_ADMIN".equals(role) && userRepository.countByRoleNameAndStatus("SUPER_ADMIN", UserStatus.ACTIF) <= 1) {
                throw new BusinessException("C'est le dernier super administrateur actif");
            }
            if ("ADMIN_ENTREPRISE".equals(role) && u.getCompany() != null && activeAdmins(u.getCompany()) <= 1) {
                throw new BusinessException("C'est le dernier administrateur actif de son entreprise : suspendez plutôt l'entreprise");
            }
        }
        audit.record(AuditAction.COMPTE_STATUT, "USER", u.getId(), u.getCompany() == null ? null : u.getCompany().getId(),
                u.getStatus() + " → " + to + (req.reason() == null || req.reason().isBlank() ? "" : " : " + req.reason().trim()));
        u.setStatus(to);
        if (to == UserStatus.ACTIF) {
            u.setFailedLoginAttempts(0);
            u.setLockedUntil(null);
        }
        notifyUser(u, to, req.reason() == null || req.reason().isBlank() ? null : req.reason().trim());
        userRepository.flush();
        return toItem(u);
    }

    private long activeAdmins(Company c) {
        return userRepository.findByCompanyIdOrderByCreatedAtAsc(c.getId()).stream()
                .filter(x -> "ADMIN_ENTREPRISE".equals(x.getRole().getName()) && x.getStatus() == UserStatus.ACTIF)
                .count();
    }

    private void notifyUser(User u, UserStatus to, String reason) {
        String subject = switch (to) {
            case ACTIF -> "Votre compte est de nouveau actif";
            case SUSPENDU -> "Votre compte est suspendu";
            case DESACTIVE -> "Votre compte est fermé";
        };
        String text = switch (to) {
            case ACTIF -> "Votre compte a été réactivé : vous pouvez de nouveau vous connecter.";
            case SUSPENDU -> "Votre compte a été suspendu par l'administrateur de la plateforme.";
            case DESACTIVE -> "Votre compte a été fermé par l'administrateur de la plateforme.";
        } + (reason == null || to == UserStatus.ACTIF ? "" : "\n\nMotif : " + reason);
        String body = "Bonjour " + u.getFirstName() + ",\n\n" + text + "\n\n" + Branding.SIGNATURE;
        String to_ = u.getEmail();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                emailService.send(to_, subject, body);
            }
        });
    }

    private static AdminUserItem toItem(User u) {
        Company c = u.getCompany();
        return new AdminUserItem(u.getId(), u.getFirstName(), u.getLastName(), u.getEmail(), u.getRole().getName(),
                u.getStatus(), u.isEmailVerified(), c == null ? null : c.getId(), c == null ? null : c.getName(), u.getCreatedAt(),
                u.getErasedAt());
    }
}
