package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.request.RecommendationRequest;
import platform.dto.response.RecommendationResponse;
import platform.entities.Application;
import platform.entities.ApplicationRecommendation;
import platform.entities.Job;
import platform.entities.User;
import platform.enums.ApplicationStatus;
import platform.enums.NotificationType;
import platform.enums.RecommendationVerdict;
import platform.enums.UserStatus;
import platform.exception.BusinessException;
import platform.exception.ForbiddenActionException;
import platform.repositories.ApplicationRecommendationRepository;
import platform.repositories.UserRepository;
import platform.security.Actor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Recommandation d'un manager : « retenir » ou « ne pas retenir », avec un commentaire facultatif.
 * C'est un avis explicite pour les RH, qui gardent la décision (étape, rejet, embauche).
 * Toute l'équipe ayant accès à la candidature la lit ; seul un manager en donne une, une par candidature,
 * qu'il peut changer ou retirer tant que la candidature est en cours.
 */
@Service
@RequiredArgsConstructor
public class ApplicationRecommendationService {

    private final RecruiterApplicationService applications;
    private final ApplicationRecommendationRepository repository;
    private final UserRepository userRepository;
    private final NotificationService notifications;
    private final AppClock clock;

    @Transactional(readOnly = true)
    public RecommendationResponse get(Actor actor, Long applicationId) {
        Application a = applications.findApplication(actor, applicationId);
        return response(actor, a);
    }

    @Transactional
    public RecommendationResponse recommend(Actor actor, Long applicationId, RecommendationRequest req) {
        Application a = applications.findApplication(actor, applicationId);
        ensureCanRecommend(actor, a);
        String comment = req.comment() == null || req.comment().isBlank() ? null : req.comment().trim();
        LocalDateTime now = clock.now();
        ApplicationRecommendation r = repository.findByApplicationIdAndAuthorId(a.getId(), actor.userId()).orElse(null);
        boolean changed;
        if (r == null) {
            r = new ApplicationRecommendation();
            r.setApplication(a);
            r.setAuthor(userRepository.getReferenceById(actor.userId()));
            r.setCreatedAt(now);
            changed = true;
        } else {
            changed = r.getVerdict() != req.verdict();
        }
        boolean edited = changed || !Objects.equals(r.getComment(), comment);
        r.setVerdict(req.verdict());
        r.setComment(comment);
        if (edited) r.setUpdatedAt(now);
        repository.save(r);
        if (changed) notifyRh(actor, a, req.verdict());
        return response(actor, a);
    }

    @Transactional
    public RecommendationResponse withdraw(Actor actor, Long applicationId) {
        Application a = applications.findApplication(actor, applicationId);
        ensureCanRecommend(actor, a);
        repository.findByApplicationIdAndAuthorId(a.getId(), actor.userId()).ifPresent(repository::delete);
        repository.flush();
        return response(actor, a);
    }

    // =================== Règles ===================

    private static boolean open(Application a) {
        return a.getStatus() == ApplicationStatus.RECUE || a.getStatus() == ApplicationStatus.EN_COURS;
    }

    private static void ensureCanRecommend(Actor actor, Application a) {
        if (!actor.isManager()) {
            throw new ForbiddenActionException("La recommandation est réservée aux managers : les RH décident directement");
        }
        if (!open(a)) {
            throw new BusinessException("Cette candidature est close : la recommandation ne peut plus être modifiée");
        }
    }

    /**
     * Prévient les RH de l'équipe de l'offre (créateur, abonnés, administrateurs ; pas les managers) ;
     * à défaut, tous les recruteurs et administrateurs actifs. Le commentaire reste dans l'application.
     */
    private void notifyRh(Actor actor, Application a, RecommendationVerdict verdict) {
        Job job = a.getJob();
        List<User> rh = notifications.recruitmentTeam(job).stream()
                .filter(u -> !"MANAGER".equals(u.getRole().getName()))
                .toList();
        if (rh.isEmpty()) {
            rh = userRepository.findByCompanyIdOrderByCreatedAtAsc(actor.companyId()).stream()
                    .filter(u -> u.getStatus() == UserStatus.ACTIF)
                    .filter(u -> !"MANAGER".equals(u.getRole().getName()))
                    .toList();
        }
        User author = userRepository.getReferenceById(actor.userId());
        notifications.notify(NotificationType.RECOMMANDATION, rh, actor.userId(),
                author.getFirstName() + " " + author.getLastName() + " recommande "
                        + (verdict == RecommendationVerdict.RETENIR ? "de retenir " : "de ne pas retenir ")
                        + NotificationService.candidateName(a),
                "Offre « " + job.getTitle() + " ».",
                NotificationService.companyLink(a), null);
    }

    // =================== Réponse ===================

    private RecommendationResponse response(Actor actor, Application a) {
        List<RecommendationResponse.Item> items = repository.findByApplicationIdOrderByUpdatedAtDesc(a.getId()).stream()
                .map(r -> toItem(r, actor)).toList();
        RecommendationResponse.Item mine = items.stream().filter(RecommendationResponse.Item::mine).findFirst().orElse(null);
        return new RecommendationResponse(actor.isManager() && open(a), mine, items);
    }

    private static RecommendationResponse.Item toItem(ApplicationRecommendation r, Actor actor) {
        User author = r.getAuthor();
        return new RecommendationResponse.Item(r.getId(),
                author == null ? "Ancien membre" : author.getFirstName() + " " + author.getLastName(),
                r.getVerdict(), r.getComment(), r.getCreatedAt(), r.getUpdatedAt(),
                author != null && author.getId().equals(actor.userId()));
    }
}
