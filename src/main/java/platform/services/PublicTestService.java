package platform.services;

import platform.enums.NotificationType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import platform.configs.AppClock;
import platform.dto.request.TestAnswerInput;
import platform.dto.request.TestSubmitRequest;
import platform.dto.response.PublicTestView;
import platform.entities.Application;
import platform.entities.TestAttempt;
import platform.entities.TestAttemptAnswer;
import platform.entities.TestQuestionOption;
import platform.enums.ApplicationStatus;
import platform.enums.TestAttemptStatus;
import platform.enums.TestQuestionType;
import platform.exception.BusinessException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.TestAttemptRepository;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Passage d'un test par le candidat, via son lien unique (7.6). Aucune connexion n'est demandée :
 * le jeton du lien (256 bits aléatoires) fait office d'accès.
 * <ul>
 *   <li>Le minuteur est tenu par le serveur : {@code mustFinishBy} est fixé au démarrage,
 *       recharger la page ne redonne pas de temps.</li>
 *   <li>Une marge de {@value #GRACE_SECONDS} s après la fin est tolérée pour la dernière sauvegarde
 *       (latence du réseau) ; au-delà, le passage est clos avec les réponses déjà enregistrées.</li>
 *   <li>Le passage est verrouillé pendant chaque écriture : aucune réponse n'est acceptée après la remise.</li>
 *   <li>Les bonnes réponses ne sont jamais envoyées au candidat (RG7).</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PublicTestService {

    static final long GRACE_SECONDS = 30;

    private final TestAttemptRepository attemptRepository;
    private final NotificationService notifications;
    private final TestGrading grading;
    private final AppClock clock;
    private final TransactionTemplate transactionTemplate;

    // =================== Candidat ===================

    /** Met aussi à jour un passage expiré ou dont le temps est écoulé. */
    @Transactional
    public PublicTestView view(String token) {
        TestAttempt a = locked(token);
        refresh(a, clock.now());
        return toView(a);
    }

    @Transactional
    public PublicTestView start(String token) {
        TestAttempt a = locked(token);
        LocalDateTime now = clock.now();
        refresh(a, now);
        switch (a.getStatus()) {
            case COMMENCE -> { return toView(a); }        // double clic ou deuxième onglet : on reprend
            case EXPIRE -> throw new BusinessException("La date limite pour commencer ce test est dépassée");
            case TERMINE, CORRIGE -> throw new BusinessException("Ce test a déjà été remis");
            default -> { }
        }
        ApplicationStatus appStatus = a.getApplication().getStatus();
        if (appStatus == ApplicationStatus.RETIREE || appStatus == ApplicationStatus.REJETEE) {
            throw new BusinessException("Cette candidature est close : le test n'est plus disponible");
        }
        a.setStatus(TestAttemptStatus.COMMENCE);
        a.setStartedAt(now);
        a.setMustFinishBy(now.plusMinutes(a.getDurationMinutes()));
        return toView(a);
    }

    /** Sauvegarde automatique d'une réponse. */
    @Transactional
    public void saveAnswer(String token, TestAnswerInput input) {
        TestAttempt a = locked(token);
        refresh(a, clock.now());
        ensureInProgress(a);
        apply(a, input);
    }

    /** Remise : enregistre les dernières réponses puis clôt le passage. Après la marge, seules les réponses
     *  déjà enregistrées comptent (le passage a été clos automatiquement). */
    @Transactional
    public PublicTestView submit(String token, TestSubmitRequest req) {
        TestAttempt a = locked(token);
        LocalDateTime now = clock.now();
        refresh(a, now);
        if (a.getStatus() == TestAttemptStatus.COMMENCE) {
            if (req != null && req.answers() != null) {
                req.answers().forEach(input -> apply(a, input));
            }
            finish(a, now.isAfter(a.getMustFinishBy()) ? a.getMustFinishBy() : now);
        } else if (a.getStatus() == TestAttemptStatus.ENVOYE) {
            throw new BusinessException("Ce test n'a pas encore commencé");
        } else if (a.getStatus() == TestAttemptStatus.EXPIRE) {
            throw new BusinessException("La date limite pour commencer ce test est dépassée");
        }
        return toView(a);                                  // déjà remis : la remise est simplement confirmée
    }

    // =================== Tâche planifiée ===================

    /** Clôt les passages dont le temps est écoulé et expire les liens non utilisés à temps. */
    public int closeOverdue() {
        LocalDateTime now = clock.now();
        List<Long> ids = new ArrayList<>(attemptRepository.findOverdueIds(now.minusSeconds(GRACE_SECONDS)));
        ids.addAll(attemptRepository.findExpiredIds(now));
        int closed = 0;
        for (Long id : ids) {
            try {
                // une transaction par passage : un échec n'empêche pas de clore les autres
                Boolean changed = transactionTemplate.execute(status -> attemptRepository.lockById(id)
                        .map(a -> {
                            TestAttemptStatus before = a.getStatus();
                            refresh(a, clock.now());
                            return before != a.getStatus();
                        })
                        .orElse(false));
                if (Boolean.TRUE.equals(changed)) closed++;
            } catch (Exception e) {
                log.error("Échec de la clôture du passage de test {}", id, e);
            }
        }
        return closed;
    }

    // =================== Règles ===================

    /** Applique l'écoulement du temps : lien expiré, ou temps écoulé (marge comprise). */
    private void refresh(TestAttempt a, LocalDateTime now) {
        if (a.getStatus() == TestAttemptStatus.ENVOYE && now.isAfter(a.getDeadline())) {
            a.setStatus(TestAttemptStatus.EXPIRE);
        } else if (a.getStatus() == TestAttemptStatus.COMMENCE
                && now.isAfter(a.getMustFinishBy().plusSeconds(GRACE_SECONDS))) {
            finish(a, a.getMustFinishBy());
        }
    }

    /** Clôture du passage et correction automatique des QCM (statut « corrigé » s'il n'y a que des QCM). */
    private void finish(TestAttempt a, LocalDateTime at) {
        a.setSubmittedAt(at);
        grading.autoGrade(a);
        Application app = a.getApplication();
        notifications.notify(NotificationType.TEST_REMIS, a.getSentBy(), null,
                NotificationService.candidateName(app) + " a remis le test « " + a.getTest().getTitle() + " »",
                a.getStatus() == TestAttemptStatus.CORRIGE ? "Corrigé automatiquement : " + a.getScorePercent() + " %."
                        : TestGrading.ungraded(a) + " question(s) à corriger.",
                NotificationService.companyLink(app));
    }

    private static void ensureInProgress(TestAttempt a) {
        switch (a.getStatus()) {
            case COMMENCE -> { }
            case ENVOYE -> throw new BusinessException("Commencez d'abord le test");
            case EXPIRE -> throw new BusinessException("La date limite pour commencer ce test est dépassée");
            default -> throw new BusinessException("Le temps est écoulé : le test a été remis");
        }
    }

    private void apply(TestAttempt a, TestAnswerInput input) {
        TestAttemptAnswer answer = a.getAnswers().stream()
                .filter(x -> x.getId().equals(input.answerId()))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Question introuvable dans ce test"));
        if (answer.getQuestionType().isChoice()) {
            Set<Long> chosen = input.selectedOptionIds() == null ? Set.of() : new LinkedHashSet<>(input.selectedOptionIds());
            Set<Long> allowed = TestGrading.options(answer).stream().map(TestQuestionOption::getId).collect(Collectors.toSet());
            if (!allowed.containsAll(chosen)) {
                throw new BusinessException("Choix invalide");
            }
            if (answer.getQuestionType() == TestQuestionType.QCM_UNIQUE && chosen.size() > 1) {
                throw new BusinessException("Une seule réponse est possible pour cette question");
            }
            answer.setSelectedOptionIds(chosen.isEmpty() ? null : grading.writeIds(List.copyOf(chosen)));
        } else {
            String text = input.answerText();
            answer.setAnswerText(text == null || text.isBlank() ? null : text);
        }
    }

    // =================== Vue ===================

    private PublicTestView toView(TestAttempt a) {
        Application app = a.getApplication();
        boolean inProgress = a.getStatus() == TestAttemptStatus.COMMENCE;
        Long remaining = inProgress
                ? Math.max(0, Duration.between(clock.now(), a.getMustFinishBy()).toSeconds())
                : null;
        List<PublicTestView.Question> questions = inProgress
                ? a.getAnswers().stream().map(this::toQuestion).toList()
                : List.of();
        int total = a.getAnswers().stream().mapToInt(TestAttemptAnswer::getPoints).sum();
        return new PublicTestView(a.getStatus(), a.getTest().getTitle(), a.getTest().getInstructions(),
                app.getJob().getCompany().getName(), app.getJob().getTitle(), app.getCandidate().getFirstName(),
                a.getDurationMinutes(), a.getDeadline(), a.getAnswers().size(), total,
                a.getStartedAt(), a.getSubmittedAt(), remaining, questions);
    }

    /** Sans {@code correct} : le candidat ne voit que les libellés des choix. */
    private PublicTestView.Question toQuestion(TestAttemptAnswer answer) {
        List<PublicTestView.Option> options = TestGrading.options(answer).stream()
                .map(o -> new PublicTestView.Option(o.getId(), o.getLabel()))
                .toList();
        return new PublicTestView.Question(answer.getId(), answer.getQuestionType(), answer.getStatement(),
                answer.getPoints(), options, grading.readIds(answer.getSelectedOptionIds()), answer.getAnswerText());
    }


    private TestAttempt locked(String token) {
        if (token == null || token.length() > 100) {
            throw new ResourceNotFoundException("Lien de test invalide");
        }
        return attemptRepository.lockByTokenHash(SecureTokens.sha256(token))
                .orElseThrow(() -> new ResourceNotFoundException("Lien de test invalide ou annulé"));
    }


}
