package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import platform.configs.AppClock;
import platform.entities.Application;
import platform.entities.Job;
import platform.entities.Notification;
import platform.entities.NotificationPreference;
import platform.entities.User;
import platform.enums.NotificationType;
import platform.enums.UserStatus;
import platform.repositories.NotificationPreferenceRepository;
import platform.repositories.NotificationRepository;
import platform.repositories.UserRepository;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Service central des notifications (8.2) : notification dans l'application et, si demandé, e-mail.
 * <ul>
 *   <li>Appelé dans la transaction de l'événement : la notification n'existe que si l'action est validée,
 *       et l'e-mail ne part qu'après la validation.</li>
 *   <li>L'auteur de l'action n'est jamais notifié de sa propre action ; les comptes inactifs sont ignorés.</li>
 *   <li>Le titre et le texte ne contiennent jamais d'information interne (RG7) : ils peuvent être lus par le candidat.</li>
 * </ul>
 * Les e-mails existants (entretiens, tests, rejet…) restent pour l'instant envoyés par leurs services ;
 * ils passeront ici avec les modèles personnalisables (8.3).
 */
@Service
@RequiredArgsConstructor
public class NotificationService {

    static final int MAX_TITLE = 200;
    static final int MAX_BODY = 1000;
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy 'à' HH:mm", Locale.FRENCH);

    private final NotificationRepository repository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final EmailService emailService;
    private final AppClock clock;
    private final UserRepository userRepository;

    @org.springframework.beans.factory.annotation.Value("${platform.frontend-url:http://localhost:4200}")
    private String frontendUrl;

    /** E-mail facultatif envoyé en plus de la notification. */
    public record Email(String subject, String body) {}

    /**
     * Notifie chaque destinataire (sans doublon), sauf l'auteur de l'action ({@code actorUserId}, peut être null),
     * selon ses préférences (8.6) : notification dans l'application, et e-mail si ce type a un e-mail facultatif
     * activé. {@code email} : contenu personnalisé de l'e-mail ; sans lui, un e-mail générique est composé.
     * Les e-mails « toujours envoyés » (entretiens, tests) partent par leurs propres services.
     */
    public void notify(NotificationType type, Collection<User> recipients, Long actorUserId,
                       String title, String body, String link, Email email) {
        Map<Long, User> unique = new LinkedHashMap<>();
        for (User u : recipients) {
            if (u == null || u.getId() == null || Objects.equals(u.getId(), actorUserId)) continue;
            if (u.getStatus() != UserStatus.ACTIF) continue;
            unique.putIfAbsent(u.getId(), u);
        }
        if (unique.isEmpty()) return;

        Map<Long, NotificationPreference> prefs = preferenceRepository
                .findByUserIdInAndNotificationType(unique.keySet(), type).stream()
                .collect(Collectors.toMap(p -> p.getUser().getId(), p -> p, (x, y) -> x));

        List<Notification> rows = new ArrayList<>();
        List<Runnable> mails = new ArrayList<>();
        for (User u : unique.values()) {
            NotificationPreference pref = prefs.get(u.getId());
            if (pref == null || pref.isInApp()) {
                Notification n = new Notification();
                n.setUser(u);
                n.setNotificationType(type);
                n.setTitle(truncate(title, MAX_TITLE));
                n.setBody(body == null ? null : truncate(body, MAX_BODY));
                n.setLink(link);
                n.setCreatedAt(clock.now());
                rows.add(n);
            }
            boolean wantsEmail = type.emailMode() == NotificationType.EmailMode.FACULTATIF
                    && (pref == null ? type.defaultEmail(isCandidate(u)) : pref.isEmail());
            if (wantsEmail && u.getEmail() != null) {
                Email content = email != null ? email : generic(u, title, body, link);
                String to = u.getEmail();
                mails.add(() -> emailService.send(to, content.subject(), content.body()));
            }
        }
        if (!rows.isEmpty()) repository.saveAll(rows);
        if (!mails.isEmpty()) afterCommit(() -> mails.forEach(Runnable::run));
    }

    /** E-mail composé à partir de la notification, avec le lien vers la page et vers les préférences. */
    private Email generic(User u, String title, String body, String link) {
        StringBuilder text = new StringBuilder("Bonjour ").append(u.getFirstName()).append(",\n\n").append(title).append('\n');
        if (body != null) text.append(body).append('\n');
        if (link != null) text.append("\nPour voir le détail : ").append(frontendUrl).append(link).append('\n');
        text.append("\nVous recevez cet e-mail selon vos préférences de notification : ")
                .append(frontendUrl).append("/notifications/preferences");
        return new Email(truncate(title, MAX_TITLE), text.toString());
    }

    static boolean isCandidate(User u) {
        return u.getRole() != null && "CANDIDAT".equals(u.getRole().getName());
    }

    public void notify(NotificationType type, User recipient, Long actorUserId, String title, String body, String link) {
        if (recipient == null) return;                       // ex. auteur de l'envoi supprimé depuis
        notify(type, List.of(recipient), actorUserId, title, body, link, null);
    }

    // =================== Destinataires et liens usuels ===================

    /**
     * Équipe prévenue des événements d'une offre (nouvelle candidature, message, évaluation…) :
     * la personne qui l'a créée, le manager désigné, les membres qui la suivent,
     * et les administrateurs de l'entreprise, qui supervisent tous les recrutements.
     * Chacun peut couper un type d'événement dans ses préférences ; l'auteur de l'action est exclu par {@link #notify}.
     */
    public Set<User> recruitmentTeam(Job job) {
        Set<User> team = new LinkedHashSet<>();
        if (job.getCreatedBy() != null) team.add(job.getCreatedBy());
        if (job.getManager() != null) team.add(job.getManager());
        job.getFollowers().stream()      // un abonné sorti de l'équipe ne reçoit plus rien
                .filter(u -> RecruiterApplicationService.canAccess(u, job))
                .forEach(team::add);
        userRepository.findByCompanyIdOrderByCreatedAtAsc(job.getCompany().getId()).stream()
                .filter(u -> u.getStatus() == UserStatus.ACTIF && "ADMIN_ENTREPRISE".equals(u.getRole().getName()))
                .forEach(team::add);
        return team;
    }

    /** Date lisible pour une notification, ex. « mardi 4 mars à 14:30 ». */
    public static String when(LocalDateTime at) {
        return at.format(WHEN);
    }

    public static User candidateUser(Application a) {
        return a.getCandidate().getUser();
    }

    public static String candidateName(Application a) {
        return a.getCandidate().getFirstName() + " " + a.getCandidate().getLastName();
    }

    public static String candidateLink(Application a) {
        return "/candidat/candidatures/" + a.getId();
    }

    public static String companyLink(Application a) {
        return "/recruteur/candidatures/" + a.getId();
    }

    // =================== Outils ===================

    private static String truncate(String value, int max) {
        String v = value.strip();
        return v.length() <= max ? v : v.substring(0, max - 1) + "…";
    }

    private static void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }
}
