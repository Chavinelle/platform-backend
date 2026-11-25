package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.request.BulkMessageRequest;
import platform.dto.request.MessageRequest;
import platform.dto.response.BulkMessageResponse;
import platform.dto.response.BulkMoveResponse;
import platform.dto.response.MessageThread;
import platform.entities.Application;
import platform.entities.ApplicationMessage;
import platform.entities.Job;
import platform.entities.User;
import platform.enums.ApplicationStatus;
import platform.enums.MessageSide;
import platform.enums.NotificationType;
import platform.exception.BusinessException;
import platform.exception.ForbiddenActionException;
import platform.repositories.ApplicationMessageRepository;
import platform.repositories.ApplicationRepository;
import platform.repositories.UserRepository;
import platform.security.Actor;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Messagerie entre le candidat et l'entreprise, par candidature (8.5).
 * <ul>
 *   <li>Ouvrir le fil marque comme lus les messages de l'autre partie.</li>
 *   <li>Chaque message notifie l'autre partie : le candidat reçoit aussi un e-mail (sans le contenu) ;
 *       côté entreprise, l'auteur et le manager de l'offre, et les membres qui ont déjà écrit dans le fil.</li>
 *   <li>Un manager lit mais n'écrit pas ; plus de nouveau message une fois la candidature retirée ou rejetée.</li>
 *   <li>Limite anti-abus : {@value #MAX_PER_HOUR} messages par heure et par candidature.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class ApplicationMessageService {

    static final int MAX_PER_HOUR = 20;

    private final ApplicationMessageRepository repository;
    private final ApplicationRepository applicationRepository;
    private final RecruiterApplicationService applications;
    private final MyApplicationService myApplications;
    private final UserRepository userRepository;
    private final NotificationService notifications;
    private final AppClock clock;

    @Value("${platform.frontend-url:http://localhost:4200}")
    private String frontendUrl;

    // =================== Entreprise ===================

    @Transactional
    public MessageThread companyThread(Actor actor, Long applicationId) {
        Application a = applications.findApplication(actor, applicationId);
        repository.markRead(a.getId(), MessageSide.CANDIDAT, clock.now());
        String closed = closedReason(a);
        if (closed == null && !RecruiterApplicationService.canManage(actor)) {
            closed = "Un manager peut lire les messages mais pas y répondre.";
        }
        return thread(a, MessageSide.ENTREPRISE, actor.userId(), true, closed);
    }

    @Transactional
    public MessageThread companySend(Actor actor, Long applicationId, MessageRequest req) {
        if (!RecruiterApplicationService.canManage(actor)) {
            throw new ForbiddenActionException("Un manager ne peut pas écrire au candidat");
        }
        Application a = applications.findApplication(actor, applicationId);
        String closed = closedReason(a);
        if (closed != null) throw new BusinessException(closed);
        if (rateLimited(a)) throw new BusinessException(RATE_LIMITED);
        ApplicationMessage m = deliver(actor, a, req.body().strip());
        return thread(m.getApplication(), MessageSide.ENTREPRISE, actor.userId(), true, null);
    }

    // =================== Envoi groupé (8.5 bis) ===================

    /**
     * Même message à plusieurs candidatures de l'offre, variables remplacées pour chacun. Chaque candidat
     * ne voit que son propre fil. Une candidature close ou au-delà de la limite est ignorée, sans bloquer les autres.
     */
    @Transactional
    public BulkMessageResponse bulkSend(Actor actor, Long jobId, BulkMessageRequest req) {
        if (!RecruiterApplicationService.canManage(actor)) {
            throw new ForbiddenActionException("Un manager ne peut pas écrire aux candidats");
        }
        Job job = applications.findJob(actor, jobId);
        String template = req.body().strip();
        ensureKnownVariables(template);

        List<Long> ids = req.applicationIds().stream().distinct().toList();
        Map<Long, Application> found = applicationRepository.findAllById(ids).stream()
                .filter(a -> a.getJob().getId().equals(job.getId()))
                .collect(Collectors.toMap(Application::getId, Function.identity()));
        int sent = 0;
        List<BulkMoveResponse.Failure> failures = new ArrayList<>();
        for (Long id : ids) {
            Application a = found.get(id);
            if (a == null) {
                failures.add(new BulkMoveResponse.Failure(id, null, "Candidature introuvable pour cette offre"));
                continue;
            }
            String body = EmailTemplateService.fill(template, EmailTemplateService.common(a));
            String problem = closedReason(a);
            if (problem == null && rateLimited(a)) problem = RATE_LIMITED;
            if (problem == null && body.length() > 5000) problem = "Message trop long une fois les variables remplacées";
            if (problem != null) {
                failures.add(new BulkMoveResponse.Failure(id, NotificationService.candidateName(a), problem));
                continue;
            }
            deliver(actor, a, body);
            sent++;
        }
        return new BulkMessageResponse(sent, failures);
    }

    /** Aperçu du message pour une candidature de l'offre (variables remplacées). */
    @Transactional(readOnly = true)
    public MessagePreview bulkPreview(Actor actor, Long jobId, Long applicationId, String template) {
        Job job = applications.findJob(actor, jobId);
        Application a = applications.findApplication(actor, applicationId);
        if (!a.getJob().getId().equals(job.getId())) {
            throw new BusinessException("Cette candidature ne concerne pas cette offre");
        }
        ensureKnownVariables(template);
        return new MessagePreview(NotificationService.candidateName(a),
                EmailTemplateService.fill(template.strip(), EmailTemplateService.common(a)));
    }

    public record MessagePreview(String candidateName, String body) {}

    // =================== Candidat ===================

    @Transactional
    public MessageThread candidateThread(Long userId, Long applicationId) {
        Application a = myApplications.findOwned(userId, applicationId);
        repository.markRead(a.getId(), MessageSide.ENTREPRISE, clock.now());
        return thread(a, MessageSide.CANDIDAT, userId, false, closedReason(a));
    }

    @Transactional
    public MessageThread candidateSend(Long userId, Long applicationId, MessageRequest req) {
        Application a = myApplications.findOwned(userId, applicationId);
        save(a, MessageSide.CANDIDAT, userId, req);

        Set<User> team = new LinkedHashSet<>(NotificationService.recruitmentTeam(a.getJob()));
        repository.findByApplicationIdOrderByCreatedAtAscIdAsc(a.getId()).stream()
                .filter(x -> x.getSenderSide() == MessageSide.ENTREPRISE && x.getSender() != null)
                .forEach(x -> team.add(x.getSender()));
        notifications.notify(NotificationType.MESSAGE_RECU, team, userId,
                "Message de " + NotificationService.candidateName(a), "Poste « " + a.getJob().getTitle() + " »",
                NotificationService.companyLink(a), null);
        return thread(a, MessageSide.CANDIDAT, userId, false, null);
    }

    // =================== Règles ===================

    /** Message de l'entreprise déposé dans le fil ; le candidat reçoit une notification et un e-mail (sans le contenu). */
    private ApplicationMessage deliver(Actor actor, Application a, String body) {
        ApplicationMessage m = store(a, MessageSide.ENTREPRISE, actor.userId(), body);
        String company = a.getJob().getCompany().getName();
        String link = NotificationService.candidateLink(a);
        notifications.notify(NotificationType.MESSAGE_RECU, List.of(NotificationService.candidateUser(a)), actor.userId(),
                "Nouveau message de " + company, "Poste « " + a.getJob().getTitle() + " »", link,
                new NotificationService.Email("Nouveau message – " + a.getJob().getTitle() + " – " + company, """
                        Bonjour %s,

                        %s vous a envoyé un message à propos de votre candidature au poste « %s ».
                        Pour le lire et y répondre, connectez-vous à votre espace :
                        %s%s

                        Cordialement,
                        L'équipe recrutement de %s""".formatted(
                        a.getCandidate().getFirstName(), company, a.getJob().getTitle(), frontendUrl, link, company)));
        return m;
    }

    private static final String RATE_LIMITED = "Trop de messages en peu de temps : réessayez dans un moment";
    private static final Set<String> BULK_VARIABLES = Set.of("prenom", "nom", "poste", "entreprise");

    private boolean rateLimited(Application a) {
        return repository.countByApplicationIdAndCreatedAtAfter(a.getId(), clock.now().minusHours(1)) >= MAX_PER_HOUR;
    }

    private static void ensureKnownVariables(String template) {
        Set<String> unknown = EmailTemplateService.unknownVariables(template, BULK_VARIABLES);
        if (!unknown.isEmpty()) {
            throw new BusinessException("Variable(s) inconnue(s) : " + String.join(", ", unknown)
                    + ". Disponibles : {prenom}, {nom}, {poste}, {entreprise}.");
        }
    }

    private ApplicationMessage save(Application a, MessageSide side, Long userId, MessageRequest req) {
        String closed = closedReason(a);
        if (closed != null) throw new BusinessException(closed);
        if (rateLimited(a)) throw new BusinessException(RATE_LIMITED);
        return store(a, side, userId, req.body().strip());
    }

    private ApplicationMessage store(Application a, MessageSide side, Long userId, String body) {
        ApplicationMessage m = new ApplicationMessage();
        m.setApplication(a);
        m.setSender(userRepository.getReferenceById(userId));
        m.setSenderSide(side);
        m.setBody(body);
        m.setCreatedAt(clock.now());
        return repository.saveAndFlush(m);
    }

    private static String closedReason(Application a) {
        if (a.getStatus() == ApplicationStatus.RETIREE) return "La candidature a été retirée : la conversation est close.";
        if (a.getStatus() == ApplicationStatus.REJETEE) return "La candidature n'a pas été retenue : la conversation est close.";
        return null;
    }

    /** {@code companyView} : l'équipe voit le nom du membre ; le candidat voit le nom de l'entreprise. */
    private MessageThread thread(Application a, MessageSide mySide, Long userId, boolean companyView, String closed) {
        String company = a.getJob().getCompany().getName();
        String candidate = NotificationService.candidateName(a);
        List<MessageThread.Message> messages = repository.findByApplicationIdOrderByCreatedAtAscIdAsc(a.getId()).stream()
                .map(m -> {
                    String author;
                    if (m.getSenderSide() == MessageSide.CANDIDAT) author = candidate;
                    else if (companyView && m.getSender() != null)
                        author = m.getSender().getFirstName() + " " + m.getSender().getLastName();
                    else author = company;
                    boolean mine = companyView ? m.getSenderSide() == mySide && m.getSender() != null
                            && Objects.equals(m.getSender().getId(), userId) : m.getSenderSide() == mySide;
                    return new MessageThread.Message(m.getId(), m.getSenderSide(), author, m.getBody(), mine,
                            m.getReadAt() != null, m.getCreatedAt());
                })
                .toList();
        return new MessageThread(messages, closed == null, closed);
    }
}
