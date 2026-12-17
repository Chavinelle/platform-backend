package platform.services;

import platform.enums.NotificationType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.response.NoteResponse;
import platform.dto.response.PersonRef;
import platform.entities.Application;
import platform.entities.ApplicationNote;
import platform.entities.Job;
import platform.entities.User;
import platform.enums.UserStatus;
import platform.exception.ForbiddenActionException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.ApplicationNoteRepository;
import platform.repositories.UserRepository;
import platform.security.Actor;

import java.util.*;

/**
 * Notes internes sur une candidature. Tout membre ayant accès à la candidature peut en écrire
 * (un manager y donne son avis) ; seul l'auteur peut modifier ou supprimer la sienne.
 * Une note peut mentionner des collègues (@Prénom Nom).
 */
@Service
@RequiredArgsConstructor
public class ApplicationNoteService {

    private final RecruiterApplicationService applications;
    private final ApplicationNoteRepository noteRepository;
    private final UserRepository userRepository;
    private final NotificationService notifications;

    @Transactional(readOnly = true)
    public List<NoteResponse> list(Actor actor, Long applicationId) {
        Application a = applications.findApplication(actor, applicationId);
        return noteRepository.findByApplicationIdOrderByCreatedAtAsc(a.getId()).stream()
                .map(n -> toResponse(n, actor)).toList();
    }

    /** Collègues que l'on peut mentionner : actifs, autres que soi, et ayant accès à cette candidature. */
    @Transactional(readOnly = true)
    public List<PersonRef> mentionable(Actor actor, Long applicationId) {
        Job job = applications.findApplication(actor, applicationId).getJob();
        return mentionableUsers(actor, job).stream()
                .map(u -> new PersonRef(u.getId(), fullName(u)))
                .sorted(Comparator.comparing(PersonRef::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Transactional
    public NoteResponse create(Actor actor, Long applicationId, String content, List<Long> mentionIds) {
        Application a = applications.findApplication(actor, applicationId);
        ApplicationNote n = new ApplicationNote();
        n.setApplication(a);
        n.setAuthor(userRepository.getReferenceById(actor.userId()));
        n.setContent(content.trim());
        n.getMentions().addAll(resolveMentions(actor, a.getJob(), n.getContent(), mentionIds));
        ApplicationNote saved = noteRepository.save(n);
        notifyMentions(actor, a, n.getMentions(), java.util.Set.of());
        return toResponse(saved, actor);
    }

    @Transactional
    public NoteResponse update(Actor actor, Long applicationId, Long noteId, String content, List<Long> mentionIds) {
        ApplicationNote n = ownNote(actor, applicationId, noteId);
        n.setContent(content.trim());
        Set<Long> before = n.getMentions().stream().map(User::getId).collect(java.util.stream.Collectors.toSet());
        n.getMentions().clear();
        n.getMentions().addAll(resolveMentions(actor, n.getApplication().getJob(), n.getContent(), mentionIds));
        notifyMentions(actor, n.getApplication(), n.getMentions(), before);
        noteRepository.flush();                                   // met à jour updatedAt avant la réponse
        return toResponse(n, actor);
    }

    @Transactional
    public void delete(Actor actor, Long applicationId, Long noteId) {
        noteRepository.delete(ownNote(actor, applicationId, noteId));
    }

    // =================== Mentions ===================

    /** Notifie les collègues nouvellement mentionnés (le contenu de la note n'est pas copié : il reste interne). */
    private void notifyMentions(Actor actor, Application a, Set<User> mentioned, Set<Long> alreadyNotified) {
        List<User> fresh = mentioned.stream().filter(u -> !alreadyNotified.contains(u.getId())).toList();
        if (fresh.isEmpty()) return;
        User author = userRepository.getReferenceById(actor.userId());
        notifications.notify(NotificationType.MENTION, fresh, actor.userId(),
                fullName(author) + " vous a mentionné(e) dans une note",
                "Candidature de " + NotificationService.candidateName(a) + " – « " + a.getJob().getTitle() + " »",
                NotificationService.companyLink(a) + "?onglet=notes", null);       // ouvre directement l'onglet « Notes »
    }

    /**
     * Ne garde que les collègues autorisés dont le « @Prénom Nom » figure encore dans le texte
     * (une mention effacée pendant la saisie n'est pas enregistrée).
     */
    private Set<User> resolveMentions(Actor actor, Job job, String content, List<Long> mentionIds) {
        if (mentionIds == null || mentionIds.isEmpty()) return Set.of();
        Set<Long> wanted = new HashSet<>(mentionIds);
        Set<User> result = new LinkedHashSet<>();
        for (User u : mentionableUsers(actor, job)) {
            if (wanted.contains(u.getId()) && content.contains("@" + fullName(u))) {
                result.add(u);
            }
        }
        return result;
    }

    private List<User> mentionableUsers(Actor actor, Job job) {
        return userRepository.findByCompanyIdOrderByCreatedAtAsc(actor.companyId()).stream()
                .filter(u -> u.getStatus() == UserStatus.ACTIF)
                .filter(u -> !u.getId().equals(actor.userId()))
                .filter(u -> RecruiterApplicationService.canAccess(u, job))
                .toList();
    }

    // =================== Outils ===================

    private ApplicationNote ownNote(Actor actor, Long applicationId, Long noteId) {
        Application a = applications.findApplication(actor, applicationId);
        ApplicationNote n = noteRepository.findByIdAndApplicationId(noteId, a.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Note introuvable"));
        if (!isAuthor(n, actor)) {
            throw new ForbiddenActionException("Vous ne pouvez modifier que vos propres notes");
        }
        return n;
    }

    private static boolean isAuthor(ApplicationNote n, Actor actor) {
        return n.getAuthor() != null && n.getAuthor().getId().equals(actor.userId());
    }

    private static String fullName(User u) {
        return u.getFirstName() + " " + u.getLastName();
    }

    private static NoteResponse toResponse(ApplicationNote n, Actor actor) {
        User author = n.getAuthor();
        return new NoteResponse(n.getId(),
                author == null ? "Ancien membre" : fullName(author),
                n.getContent(), n.getCreatedAt(), n.getUpdatedAt(),
                n.getUpdatedAt().isAfter(n.getCreatedAt().plusSeconds(5)), isAuthor(n, actor),
                n.getMentions().stream().map(u -> new PersonRef(u.getId(), fullName(u))).toList());
    }
}
