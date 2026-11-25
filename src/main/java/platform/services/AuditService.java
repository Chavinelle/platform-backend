package platform.services;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import platform.configs.AppClock;
import platform.entities.AuditLog;
import platform.entities.User;
import platform.enums.AuditAction;
import platform.security.CustomUserDetails;

/**
 * Journal d'audit (10.5). Appelé dans la transaction de l'action ({@link Propagation#MANDATORY}) :
 * une action annulée ne laisse pas de trace, une action validée est toujours journalisée.
 * Jamais de mot de passe ni de donnée de candidat : seulement des identifiants et des libellés courts.
 */
@Service
@RequiredArgsConstructor
public class AuditService {

    static final int MAX_DETAIL = 500;

    private final platform.repositories.AuditLogRepository repository;
    private final AppClock clock;

    /** L'auteur est l'utilisateur connecté (aucun s'il n'y en a pas). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditAction action, String targetType, Long targetId, Long companyId, String detail) {
        User actor = currentUser();
        write(action, actor, targetType, targetId, companyId, detail);
    }

    /** Auteur explicite (connexion : personne n'est encore authentifié). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordAs(User actor, AuditAction action, String targetType, Long targetId, Long companyId, String detail) {
        write(action, actor, targetType, targetId, companyId, detail);
    }

    private void write(AuditAction action, User actor, String targetType, Long targetId, Long companyId, String detail) {
        AuditLog e = new AuditLog();
        e.setOccurredAt(clock.now());
        if (actor != null) {
            e.setActorId(actor.getId());
            e.setActorEmail(actor.getEmail());
            e.setActorRole(actor.getRole() == null ? null : actor.getRole().getName());
        }
        e.setAction(action);
        e.setTargetType(targetType);
        e.setTargetId(targetId);
        e.setCompanyId(companyId);
        e.setDetail(detail == null ? null : detail.length() > MAX_DETAIL ? detail.substring(0, MAX_DETAIL - 1) + "…" : detail);
        e.setIpHash(ipHash());
        repository.save(e);
    }

    private static User currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof CustomUserDetails u ? u.getUser() : null;
    }

    private static String ipHash() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest req = attrs.getRequest();
            return req.getRemoteAddr() == null ? null : SecureTokens.sha256("audit:" + req.getRemoteAddr());
        }
        return null;                                    // tâche planifiée, démarrage
    }
}
