package platform.services;

import platform.enums.NotificationType;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.request.EvaluationCreateRequest;
import platform.dto.request.EvaluationSaveRequest;
import platform.dto.request.EvaluationScoreInput;
import platform.dto.response.EvaluationScoreView;
import platform.dto.response.EvaluationView;
import platform.dto.response.EvaluationsResponse;
import platform.entities.*;
import platform.enums.ApplicationStatus;
import platform.enums.EvaluationStatus;
import platform.exception.BusinessException;
import platform.exception.ConflictException;
import platform.exception.ForbiddenActionException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.ApplicationRepository;
import platform.repositories.EvaluationRepository;
import platform.repositories.InterviewRepository;
import platform.repositories.UserRepository;
import platform.security.Actor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Évaluations structurées d'une candidature (7.3) et masquage des notes des autres (7.4, RG10).
 * <ul>
 *   <li>Tout membre ayant accès à la candidature peut évaluer (un manager « donne un avis et une note »).</li>
 *   <li>Brouillon : tout est facultatif et invisible des autres. Soumission : définitive, tout est obligatoire.</li>
 *   <li>Score d'une évaluation = moyenne pondérée des notes (sur 5) × 20, donc sur 100.</li>
 *   <li>Score global de la candidature = moyenne des évaluations soumises (colonne applications.score).</li>
 *   <li>RG10 : un évaluateur (brouillon commencé, ou désigné sur l'offre) ne voit les évaluations des autres
 *       et le score global qu'après avoir soumis la sienne. Un membre qui n'évalue pas (RH) voit tout.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class EvaluationService {

    private static final BigDecimal TWENTY = BigDecimal.valueOf(20);

    private final RecruiterApplicationService applications;
    private final NotificationService notifications;
    private final EvaluationTemplateService templates;
    private final EvaluationRepository evaluationRepository;
    private final ApplicationRepository applicationRepository;
    private final InterviewRepository interviewRepository;
    private final UserRepository userRepository;
    private final AppClock clock;

    // =================== Lecture (RG10) ===================

    @Transactional(readOnly = true)
    public EvaluationsResponse list(Actor actor, Long applicationId) {
        Application a = applications.findApplication(actor, applicationId);
        List<Evaluation> all = evaluationRepository.findByApplicationIdOrderByCreatedAtAsc(a.getId());

        List<Evaluation> mine = all.stream().filter(e -> isMine(e, actor)).toList();
        List<Evaluation> othersSubmitted = all.stream()
                .filter(e -> !isMine(e, actor) && e.getStatus() == EvaluationStatus.SOUMISE).toList();
        int submittedCount = (int) all.stream().filter(e -> e.getStatus() == EvaluationStatus.SOUMISE).count();

        boolean visible = othersVisible(actor, a.getJob(), mine);
        return new EvaluationsResponse(
                mine.stream().map(e -> toView(e, true)).toList(),
                visible ? othersSubmitted.stream().map(e -> toView(e, false)).toList() : List.of(),
                visible,
                submittedCount,
                visible ? a.getScore() : null);
    }

    /**
     * RG10. Visible si j'ai soumis au moins une évaluation de cette candidature,
     * ou si je ne suis pas évaluateur : aucun brouillon en cours, pas désigné sur l'offre, pas manager.
     * {@code mine} : mes évaluations de cette candidature. Réutilisé par la liste et la comparaison (7.8).
     */
    static boolean othersVisible(Actor actor, Job job, List<Evaluation> mine) {
        if (mine.stream().anyMatch(e -> e.getStatus() == EvaluationStatus.SOUMISE)) return true;
        if (!mine.isEmpty()) return false;                                   // brouillon en cours
        boolean designated = (job.getManager() != null && job.getManager().getId().equals(actor.userId()))
                || job.getEvaluators().stream().anyMatch(u -> u.getId().equals(actor.userId()));
        return !designated && !actor.isManager();
    }

    // =================== Brouillon ===================

    @Transactional
    public EvaluationView create(Actor actor, Long applicationId, EvaluationCreateRequest req) {
        Application a = applications.findApplication(actor, applicationId);
        if (a.getStatus() == ApplicationStatus.RETIREE) {
            throw new BusinessException("Le candidat a retiré sa candidature");
        }
        EvaluationTemplate template = templates.activeOrDefault(actor, req.templateId());
        Interview interview = null;
        if (req.interviewId() != null) {
            interview = interviewRepository.findByIdAndApplicationId(req.interviewId(), a.getId())
                    .orElseThrow(() -> new BusinessException("Cet entretien ne concerne pas cette candidature"));
        }

        Evaluation e = new Evaluation();
        e.setApplication(a);
        e.setTemplate(template);
        e.setEvaluator(userRepository.getReferenceById(actor.userId()));
        e.setInterview(interview);
        // libellés et poids copiés : la grille peut évoluer sans changer cette évaluation
        for (EvaluationCriterion c : template.getCriteria()) {
            EvaluationScore s = new EvaluationScore();
            s.setEvaluation(e);
            s.setCriterion(c);
            s.setLabel(c.getLabel());
            s.setWeight(c.getWeight());
            s.setSortOrder(c.getSortOrder());
            e.getScores().add(s);
        }
        try {
            evaluationRepository.saveAndFlush(e);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Vous avez déjà une évaluation avec la grille « " + template.getName() + " »");
        }
        return toView(e, true);
    }

    @Transactional
    public EvaluationView saveDraft(Actor actor, Long applicationId, Long evaluationId, EvaluationSaveRequest req) {
        Evaluation e = ownDraft(actor, applicationId, evaluationId, req.version());
        apply(e, req);
        evaluationRepository.flush();
        return toView(e, true);
    }

    @Transactional
    public void deleteDraft(Actor actor, Long applicationId, Long evaluationId) {
        Evaluation e = own(actor, applicationId, evaluationId);
        if (e.getStatus() != EvaluationStatus.BROUILLON) {
            throw new BusinessException("Une évaluation soumise ne peut plus être supprimée");
        }
        evaluationRepository.delete(e);
    }

    // =================== Soumission ===================

    @Transactional
    public EvaluationView submit(Actor actor, Long applicationId, Long evaluationId, EvaluationSaveRequest req) {
        Evaluation e = ownDraft(actor, applicationId, evaluationId, req.version());
        // deux soumissions simultanées passent l'une après l'autre : la moyenne globale tient compte des deux
        applicationRepository.lockById(e.getApplication().getId());
        apply(e, req);

        if (e.getScores().stream().anyMatch(s -> s.getScore() == null)) {
            throw new BusinessException("Notez tous les critères avant de soumettre");
        }
        if (e.getOpinion() == null) {
            throw new BusinessException("Donnez votre avis final avant de soumettre");
        }
        e.setScore(score(e.getScores()));
        e.setStatus(EvaluationStatus.SOUMISE);
        e.setSubmittedAt(clock.now());
        evaluationRepository.flush();

        refreshGlobalScore(e.getApplication());
        Application app = e.getApplication();
        User evaluator = e.getEvaluator();
        // RG10 : ni note ni avis dans la notification
        notifications.notify(NotificationType.EVALUATION_SOUMISE, NotificationService.recruitmentTeam(app.getJob()), actor.userId(),
                "Évaluation de " + NotificationService.candidateName(app) + " soumise",
                "Par " + evaluator.getFirstName() + " " + evaluator.getLastName() + ".",
                NotificationService.companyLink(app), null);
        return toView(e, true);
    }

    /** Moyenne pondérée des notes sur 5, ramenée sur 100. */
    static BigDecimal score(List<EvaluationScore> scores) {
        long weighted = scores.stream().mapToLong(s -> (long) s.getWeight() * s.getScore()).sum();
        long weights = scores.stream().mapToLong(EvaluationScore::getWeight).sum();
        return BigDecimal.valueOf(weighted).multiply(TWENTY)
                .divide(BigDecimal.valueOf(weights), 2, RoundingMode.HALF_UP);
    }

    /** Score global = moyenne des évaluations soumises de la candidature. */
    private void refreshGlobalScore(Application a) {
        List<BigDecimal> submitted = evaluationRepository.findByApplicationIdOrderByCreatedAtAsc(a.getId()).stream()
                .filter(x -> x.getStatus() == EvaluationStatus.SOUMISE)
                .map(Evaluation::getScore)
                .toList();
        a.setScore(submitted.isEmpty() ? null
                : submitted.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                        .divide(BigDecimal.valueOf(submitted.size()), 2, RoundingMode.HALF_UP));
        applicationRepository.save(a);
    }

    // =================== Outils ===================

    private static void apply(Evaluation e, EvaluationSaveRequest req) {
        Map<Long, EvaluationScore> byId = e.getScores().stream()
                .collect(Collectors.toMap(EvaluationScore::getId, Function.identity()));
        for (EvaluationScoreInput in : req.scores()) {
            EvaluationScore s = byId.get(in.scoreId());
            if (s == null) {
                throw new BusinessException("Une note concerne un critère qui ne fait pas partie de cette évaluation");
            }
            s.setScore(in.score() == null ? null : in.score().shortValue());
            s.setComment(clean(in.comment()));
        }
        e.setOpinion(req.opinion());
        e.setComment(clean(req.comment()));
    }

    private Evaluation ownDraft(Actor actor, Long applicationId, Long evaluationId, Long version) {
        Evaluation e = own(actor, applicationId, evaluationId);
        if (!e.getVersion().equals(version)) {
            throw new ConflictException("Cette évaluation a été modifiée depuis un autre onglet. Rechargez la page.");
        }
        if (e.getStatus() != EvaluationStatus.BROUILLON) {
            throw new BusinessException("Cette évaluation est déjà soumise : elle n'est plus modifiable");
        }
        return e;
    }

    private Evaluation own(Actor actor, Long applicationId, Long evaluationId) {
        Application a = applications.findApplication(actor, applicationId);
        Evaluation e = evaluationRepository.findByIdAndApplicationId(evaluationId, a.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Évaluation introuvable"));
        if (!isMine(e, actor)) {
            throw new ForbiddenActionException("Vous ne pouvez modifier que vos propres évaluations");
        }
        return e;
    }

    private static boolean isMine(Evaluation e, Actor actor) {
        return e.getEvaluator() != null && e.getEvaluator().getId().equals(actor.userId());
    }

    private static EvaluationView toView(Evaluation e, boolean mine) {
        int total = e.getScores().stream().mapToInt(EvaluationScore::getWeight).sum();
        User evaluator = e.getEvaluator();
        return new EvaluationView(e.getId(), e.getVersion(), e.getTemplate().getId(), e.getTemplate().getName(),
                evaluator == null ? "Ancien membre" : evaluator.getFirstName() + " " + evaluator.getLastName(),
                mine, e.getStatus(), e.getOpinion(), e.getComment(), e.getScore(), e.getSubmittedAt(),
                e.getInterview() == null ? null : e.getInterview().getId(),
                e.getInterview() == null ? null : e.getInterview().getStartsAt(),
                e.getScores().stream().map(s -> new EvaluationScoreView(s.getId(), s.getLabel(), s.getWeight(),
                        total == 0 ? 0 : Math.round(s.getWeight() * 100f / total), s.getScore(), s.getComment())).toList(),
                e.getUpdatedAt());
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
