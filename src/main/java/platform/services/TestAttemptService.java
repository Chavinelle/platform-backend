package platform.services;

import platform.enums.NotificationType;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import platform.configs.AppClock;
import platform.dto.request.GradeAnswerRequest;
import platform.dto.request.SendTestRequest;
import platform.dto.response.TestAttemptDetail;
import platform.dto.response.TestAttemptView;
import platform.entities.Application;
import platform.entities.CandidateProfile;
import platform.entities.OnlineTest;
import platform.entities.TestAttempt;
import platform.entities.TestAttemptAnswer;
import platform.entities.TestQuestion;
import platform.entities.User;
import platform.enums.ApplicationStatus;
import platform.enums.EmailTemplateType;
import platform.enums.TestAttemptStatus;
import platform.exception.BusinessException;
import platform.exception.ConflictException;
import platform.exception.ForbiddenActionException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.OnlineTestRepository;
import platform.repositories.TestAttemptRepository;
import platform.repositories.UserRepository;
import platform.security.Actor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Envoi d'un test à un candidat (7.6), depuis la fiche candidature.
 * <ul>
 *   <li>Le candidat reçoit un lien unique par e-mail ; seule l'empreinte du jeton est enregistrée.</li>
 *   <li>Les questions sont copiées dans le passage au moment de l'envoi : le test envoyé ne change plus.</li>
 *   <li>Un seul passage en attente ou en cours par test et par candidature.</li>
 *   <li>Un envoi pas encore commencé peut être annulé (le lien cesse de fonctionner).</li>
 *   <li>Un manager consulte les passages, mais n'envoie ni n'annule.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class TestAttemptService {

    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("EEEE d MMMM yyyy 'à' HH:mm", Locale.FRENCH);
    private static final EnumSet<TestAttemptStatus> OPEN = EnumSet.of(TestAttemptStatus.ENVOYE, TestAttemptStatus.COMMENCE);
    private static final EnumSet<ApplicationStatus> CLOSED = EnumSet.of(ApplicationStatus.RETIREE, ApplicationStatus.REJETEE);

    private final RecruiterApplicationService applications;
    private final NotificationService notifications;
    private final OnlineTestRepository testRepository;
    private final TestAttemptRepository attemptRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final TestGrading grading;
    private final EmailTemplateService emailTemplates;
    private final AppClock clock;

    @Value("${platform.frontend-url:http://localhost:4200}")
    private String frontendUrl;

    @Transactional(readOnly = true)
    public List<TestAttemptView> list(Actor actor, Long applicationId) {
        Application a = applications.findApplication(actor, applicationId);
        return attemptRepository.findByApplicationIdOrderByCreatedAtDesc(a.getId()).stream()
                .map(TestAttemptService::toView)
                .toList();
    }

    @Transactional
    public TestAttemptView send(Actor actor, Long applicationId, SendTestRequest req) {
        ensureCanManage(actor);
        Application a = applications.findApplication(actor, applicationId);
        if (CLOSED.contains(a.getStatus())) {
            throw new BusinessException("Impossible d'envoyer un test : la candidature est "
                    + (a.getStatus() == ApplicationStatus.RETIREE ? "retirée" : "rejetée"));
        }
        // même verrou que la modification du test : il ne peut pas changer pendant l'envoi
        OnlineTest test = testRepository.lockByIdAndCompanyId(req.testId(), actor.companyId())
                .orElseThrow(() -> new ResourceNotFoundException("Test introuvable"));
        if (test.isArchived()) {
            throw new BusinessException("Ce test est archivé");
        }
        if (test.getQuestions().isEmpty()) {
            throw new BusinessException("Ce test ne contient aucune question");
        }
        if (attemptRepository.existsByTestIdAndApplicationIdAndStatusIn(test.getId(), a.getId(), OPEN)) {
            throw new ConflictException("Ce test a déjà été envoyé à ce candidat et n'est pas encore terminé");
        }

        String token = SecureTokens.newToken();
        TestAttempt attempt = new TestAttempt();
        attempt.setTest(test);
        attempt.setApplication(a);
        attempt.setTokenHash(SecureTokens.sha256(token));
        attempt.setStatus(TestAttemptStatus.ENVOYE);
        attempt.setDeadline(clock.now().plusDays(req.deadlineDays()));
        attempt.setDurationMinutes(test.getDurationMinutes());
        attempt.setSentBy(userRepository.getReferenceById(actor.userId()));
        List<TestQuestion> questions = test.getQuestions();
        for (int i = 0; i < questions.size(); i++) {
            TestQuestion q = questions.get(i);
            TestAttemptAnswer answer = new TestAttemptAnswer();
            answer.setAttempt(attempt);
            answer.setQuestion(q);
            answer.setQuestionType(q.getQuestionType());
            answer.setStatement(q.getStatement());
            answer.setPoints(q.getPoints());
            answer.setSortOrder(i);
            attempt.getAnswers().add(answer);
        }
        attemptRepository.saveAndFlush(attempt);       // l'index unique tranche entre deux envois simultanés

        sendInvitation(attempt, token, clean(req.message()));
        notifications.notify(NotificationType.TEST_RECU, NotificationService.candidateUser(a), actor.userId(),
                "Test en ligne : « " + test.getTitle() + " »",
                "Le lien vous a été envoyé par e-mail. À commencer avant le "
                        + NotificationService.when(attempt.getDeadline()) + ".",
                NotificationService.candidateLink(a));
        return toView(attempt);
    }

    /** Annule un envoi que le candidat n'a pas encore commencé : le lien cesse de fonctionner. */
    @Transactional
    public void cancel(Actor actor, Long applicationId, Long attemptId) {
        ensureCanManage(actor);
        Application a = applications.findApplication(actor, applicationId);
        // verrouillé : le candidat ne peut pas commencer pendant l'annulation
        TestAttempt attempt = attemptRepository.lockById(attemptId)
                .filter(t -> t.getApplication().getId().equals(a.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Envoi introuvable"));
        if (attempt.getStatus() != TestAttemptStatus.ENVOYE) {
            throw new BusinessException(attempt.getStatus() == TestAttemptStatus.COMMENCE
                    ? "Le candidat a déjà commencé ce test : il ne peut plus être annulé"
                    : "Ce test n'est plus en attente");
        }
        sendCancellation(attempt);
        attemptRepository.delete(attempt);
    }

    // =================== Correction (7.7) ===================

    /** Réponses d'un passage remis, avec les bonnes réponses : uniquement pour l'équipe. */
    @Transactional(readOnly = true)
    public TestAttemptDetail detail(Actor actor, Long applicationId, Long attemptId) {
        Application a = applications.findApplication(actor, applicationId);
        TestAttempt attempt = attemptRepository.findByIdAndApplicationId(attemptId, a.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Passage introuvable"));
        ensureFinished(attempt);
        return toDetail(attempt);
    }

    /**
     * Note d'une question ouverte ou d'un exercice de code (tout membre ayant accès à la candidature :
     * un manager technique peut corriger). Une note peut être modifiée ensuite ; le score est recalculé.
     */
    @Transactional
    public TestAttemptDetail grade(Actor actor, Long applicationId, Long attemptId, Long answerId, GradeAnswerRequest req) {
        Application a = applications.findApplication(actor, applicationId);
        // verrouillé : deux correcteurs simultanés ne faussent pas les totaux
        TestAttempt attempt = attemptRepository.lockById(attemptId)
                .filter(t -> t.getApplication().getId().equals(a.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Passage introuvable"));
        ensureFinished(attempt);
        TestAttemptAnswer answer = attempt.getAnswers().stream()
                .filter(x -> x.getId().equals(answerId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Question introuvable dans ce passage"));
        if (answer.getQuestionType().isChoice()) {
            throw new BusinessException("Les QCM sont corrigés automatiquement");
        }
        if (req.points().compareTo(BigDecimal.valueOf(answer.getPoints())) > 0) {
            throw new BusinessException("Maximum pour cette question : " + answer.getPoints() + " points");
        }
        answer.setPointsAwarded(req.points().setScale(2, RoundingMode.HALF_UP));
        answer.setGraderComment(clean(req.comment()));
        grading.recompute(attempt);
        attemptRepository.flush();
        return toDetail(attempt);
    }

    private TestAttemptDetail toDetail(TestAttempt attempt) {
        List<TestAttemptDetail.Answer> answers = attempt.getAnswers().stream().map(x -> {
            Set<Long> selected = grading.selectedIds(x);
            List<TestAttemptDetail.Option> options = TestGrading.options(x).stream()
                    .map(o -> new TestAttemptDetail.Option(o.getId(), o.getLabel(), o.isCorrect(), selected.contains(o.getId())))
                    .toList();
            return new TestAttemptDetail.Answer(x.getId(), x.getQuestionType(), x.getStatement(), x.getPoints(),
                    options, x.getAnswerText(), x.getAutoCorrect(), x.getPointsAwarded(), x.getGraderComment());
        }).toList();
        return new TestAttemptDetail(toView(attempt), answers);
    }

    private static boolean finished(TestAttempt t) {
        return t.getStatus() == TestAttemptStatus.TERMINE || t.getStatus() == TestAttemptStatus.CORRIGE;
    }

    private static void ensureFinished(TestAttempt t) {
        if (!finished(t)) {
            throw new BusinessException("Les réponses sont visibles une fois le test remis");
        }
    }

    // =================== E-mails (envoyés après validation de la transaction) ===================

    private void sendInvitation(TestAttempt attempt, String token, String message) {
        int questions = attempt.getAnswers().size();
        emailTemplates.sendAfterCommit(EmailTemplateType.TEST_ENVOI, attempt.getApplication(), Map.of(
                "test", attempt.getTest().getTitle(),
                "nb_questions", String.valueOf(questions),
                "duree", String.valueOf(attempt.getDurationMinutes()),
                "date_limite", attempt.getDeadline().format(WHEN),
                "message", message == null ? "" : message,
                "lien", frontendUrl + "/test/" + token));
    }

    private void sendCancellation(TestAttempt attempt) {
        Application a = attempt.getApplication();
        CandidateProfile c = a.getCandidate();
        String company = a.getJob().getCompany().getName();
        String body = """
                Bonjour %s,

                Le test « %s » qui vous avait été envoyé pour le poste « %s » a été annulé : le lien reçu ne fonctionne plus.
                Vous n'avez rien à faire.

                Cordialement,
                L'équipe recrutement de %s""".formatted(
                c.getFirstName(), attempt.getTest().getTitle(), a.getJob().getTitle(), company);
        afterCommit(c.getUser().getEmail(), "Test annulé – " + a.getJob().getTitle() + " – " + company, body);
    }

    private void afterCommit(String to, String subject, String body) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                emailService.send(to, subject, body);
            }
        });
    }

    // =================== Outils ===================

    static TestAttemptView toView(TestAttempt t) {
        User by = t.getSentBy();
        return new TestAttemptView(t.getId(), t.getTest().getId(), t.getTest().getTitle(), t.getStatus(),
                t.getDeadline(), t.getDurationMinutes(), t.getStartedAt(), t.getMustFinishBy(), t.getSubmittedAt(),
                t.getAnswers().size(), t.getAutoScore(), t.getManualScore(), t.getMaxScore(), t.getScorePercent(),
                finished(t) ? TestGrading.ungraded(t) : 0,
                by == null ? null : by.getFirstName() + " " + by.getLastName(), t.getCreatedAt());
    }

    private static void ensureCanManage(Actor actor) {
        if (!RecruiterApplicationService.canManage(actor)) {
            throw new ForbiddenActionException("Un manager ne peut pas envoyer ni annuler de test");
        }
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
