package platform.services;

import platform.enums.NotificationType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.request.InterviewCancelRequest;
import platform.dto.request.InterviewParticipantsRequest;
import platform.dto.request.InterviewRequest;
import platform.dto.request.InterviewRescheduleRequest;
import platform.dto.response.InterviewView;
import platform.dto.response.PersonRef;
import platform.entities.Application;
import platform.entities.Interview;
import platform.entities.Job;
import platform.entities.User;
import platform.enums.ApplicationStatus;
import platform.enums.InterviewStatus;
import platform.enums.InterviewType;
import platform.enums.UserStatus;
import platform.exception.BusinessException;
import platform.exception.ConflictException;
import platform.exception.ForbiddenActionException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.InterviewRepository;
import platform.repositories.UserRepository;
import platform.security.Actor;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Planification des entretiens (M7).
 * RG9 : un participant ne peut pas avoir deux entretiens actifs qui se chevauchent.
 */
@Service
@RequiredArgsConstructor
public class InterviewService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH:mm");
    private static final Set<ApplicationStatus> CLOSED = EnumSet.of(ApplicationStatus.RETIREE, ApplicationStatus.REJETEE);

    private final RecruiterApplicationService applications;
    private final NotificationService notifications;
    private final InterviewRepository interviewRepository;
    private final UserRepository userRepository;
    private final InterviewMailer mailer;
    private final AppClock clock;

    @Transactional(readOnly = true)
    public List<InterviewView> list(Actor actor, Long applicationId) {
        Application a = applications.findApplication(actor, applicationId);
        return interviewRepository.findByApplicationIdOrderByStartsAtAsc(a.getId()).stream()
                .map(InterviewService::toView).toList();
    }

    /** Membres qui peuvent mener l'entretien : actifs et ayant accès à l'offre (soi-même compris). */
    @Transactional(readOnly = true)
    public List<PersonRef> participantOptions(Actor actor, Long applicationId) {
        Job job = applications.findApplication(actor, applicationId).getJob();
        return eligible(actor, job).stream()
                .map(u -> new PersonRef(u.getId(), fullName(u)))
                .sorted(Comparator.comparing(PersonRef::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Transactional
    public InterviewView create(Actor actor, Long applicationId, InterviewRequest req) {
        if (!RecruiterApplicationService.canManage(actor)) {
            throw new ForbiddenActionException("Un manager ne peut pas planifier d'entretien");
        }
        Application a = applications.findApplication(actor, applicationId);
        if (CLOSED.contains(a.getStatus())) {
            throw new BusinessException("Impossible de planifier un entretien : la candidature est "
                    + (a.getStatus() == ApplicationStatus.RETIREE ? "retirée" : "rejetée"));
        }
        if (!req.startsAt().isAfter(clock.now())) {
            throw new BusinessException("L'entretien doit être planifié dans le futur");
        }
        Place place = place(req);
        Set<User> participants = resolveParticipants(actor, a.getJob(), req.participantIds());

        Interview i = new Interview();
        i.setApplication(a);
        i.setInterviewType(req.type());
        i.setStatus(InterviewStatus.PROPOSE);
        i.schedule(req.startsAt(), req.durationMinutes());
        i.setLocation(place.location());
        i.setMeetingUrl(place.meetingUrl());
        i.setCandidateMessage(clean(req.candidateMessage()));
        i.getParticipants().addAll(participants);
        i.setCreatedBy(userRepository.getReferenceById(actor.userId()));
        i.resetReminders(clock.now());

        ensureNoConflict(participants, i.getStartsAt(), i.getEndsAt(), 0L);
        interviewRepository.save(i);
        mailer.sendInvitations(i);                   // envoyées seulement si la transaction est validée
        String when = NotificationService.when(i.getStartsAt());
        notifications.notify(NotificationType.ENTRETIEN_INVITATION, NotificationService.candidateUser(a), actor.userId(),
                "Invitation à un entretien", "Poste « " + a.getJob().getTitle() + " », " + when + ". Merci de confirmer.",
                NotificationService.candidateLink(a));
        notifications.notify(NotificationType.ENTRETIEN_PLANIFIE, i.getParticipants(), actor.userId(),
                "Entretien avec " + NotificationService.candidateName(a), when, NotificationService.companyLink(a), null);
        return toView(i);
    }

    // =================== Report et annulation (6.5) ===================

    /**
     * Report : nouveau créneau (et éventuellement lieu, participants, consignes).
     * Le candidat doit confirmer à nouveau ; chacun reçoit l'événement d'agenda mis à jour,
     * et les participants retirés reçoivent son annulation.
     */
    @Transactional
    public InterviewView reschedule(Actor actor, Long applicationId, Long interviewId, InterviewRescheduleRequest req) {
        Interview i = editable(actor, applicationId, interviewId, req.version());
        if (!req.startsAt().isAfter(clock.now())) {
            throw new BusinessException("Le nouveau créneau doit être dans le futur");
        }
        InterviewRequest data = req.asRequest();
        Place place = place(data);
        Set<User> participants = resolveParticipants(actor, i.getApplication().getJob(), data.participantIds());
        ensureNoConflict(participants, req.startsAt(), req.startsAt().plusMinutes(req.durationMinutes()), i.getId());

        Set<User> removed = new LinkedHashSet<>(i.getParticipants());
        removed.removeAll(participants);
        InterviewMailer.Snapshot before = mailer.snapshot(i);

        i.setInterviewType(req.type());
        i.schedule(req.startsAt(), req.durationMinutes());
        i.setLocation(place.location());
        i.setMeetingUrl(place.meetingUrl());
        i.setCandidateMessage(clean(req.candidateMessage()));
        i.getParticipants().clear();
        i.getParticipants().addAll(participants);
        i.setStatus(InterviewStatus.REPORTE);
        // la réponse portait sur l'ancien créneau : le candidat doit confirmer le nouveau
        i.setCandidateResponse(null);
        i.setCandidateComment(null);
        i.setCandidateProposedAt(null);
        i.setRespondedAt(null);
        // nouveaux rappels pour le nouveau créneau
        i.resetReminders(clock.now());
        i.setIcsSequence(i.getIcsSequence() + 1);

        mailer.sendRescheduled(i, before, removed);
        Application app = i.getApplication();
        String when = NotificationService.when(i.getStartsAt());
        notifications.notify(NotificationType.ENTRETIEN_MODIFIE, NotificationService.candidateUser(app), actor.userId(),
                "Entretien reporté", "Poste « " + app.getJob().getTitle() + " » : nouveau créneau " + when + ", à confirmer.",
                NotificationService.candidateLink(app));
        Set<User> team = new LinkedHashSet<>(i.getParticipants());
        team.addAll(removed);
        notifications.notify(NotificationType.ENTRETIEN_MODIFIE, team, actor.userId(),
                "Entretien avec " + NotificationService.candidateName(app) + " reporté", "Nouveau créneau : " + when,
                NotificationService.companyLink(app), null);
        interviewRepository.flush();
        return toView(i);
    }

    /**
     * Changement d'équipe : ajouter, retirer ou remplacer des participants sans déplacer le créneau.
     * Le candidat n'est pas sollicité (sa confirmation reste valable) ; les personnes ajoutées reçoivent
     * l'invitation et l'événement d'agenda, les personnes retirées son annulation.
     */
    @Transactional
    public InterviewView updateParticipants(Actor actor, Long applicationId, Long interviewId,
                                            InterviewParticipantsRequest req) {
        Interview i = editable(actor, applicationId, interviewId, req.version());
        if (!i.getEndsAt().isAfter(clock.now())) {
            throw new BusinessException("Cet entretien est passé : son équipe ne peut plus être modifiée");
        }
        Set<User> participants = resolveParticipants(actor, i.getApplication().getJob(), req.participantIds());

        Set<User> added = new LinkedHashSet<>(participants);
        added.removeAll(i.getParticipants());
        Set<User> removed = new LinkedHashSet<>(i.getParticipants());
        removed.removeAll(participants);
        if (added.isEmpty() && removed.isEmpty()) {
            return toView(i);
        }
        // seules les personnes ajoutées peuvent créer un conflit d'horaire (RG9)
        if (!added.isEmpty()) {
            ensureNoConflict(added, i.getStartsAt(), i.getEndsAt(), i.getId());
        }

        i.getParticipants().clear();
        i.getParticipants().addAll(participants);
        i.setIcsSequence(i.getIcsSequence() + 1);
        mailer.sendTeamChanged(i, added, removed);

        Application app = i.getApplication();
        String when = NotificationService.when(i.getStartsAt());
        String candidate = NotificationService.candidateName(app);
        notifications.notify(NotificationType.ENTRETIEN_PLANIFIE, added, actor.userId(),
                "Entretien avec " + candidate, "Vous avez été ajouté·e à l'entretien du " + when + ".",
                NotificationService.companyLink(app), null);
        notifications.notify(NotificationType.ENTRETIEN_ANNULE, removed, actor.userId(),
                "Entretien avec " + candidate, "Vous ne participez plus à l'entretien du " + when + ".",
                NotificationService.companyLink(app), null);
        interviewRepository.flush();
        return toView(i);
    }

    /** Annulation par l'entreprise : motif interne (RG7), toutes les parties sont prévenues. */
    @Transactional
    public InterviewView cancel(Actor actor, Long applicationId, Long interviewId, InterviewCancelRequest req) {
        Interview i = editable(actor, applicationId, interviewId, req.version());
        i.setStatus(InterviewStatus.ANNULE);
        i.setCancelReason(req.reason().trim());
        i.setIcsSequence(i.getIcsSequence() + 1);
        mailer.sendCancelled(i, clean(req.candidateMessage()));
        Application app = i.getApplication();
        String when = NotificationService.when(i.getStartsAt());
        // le motif est interne (RG7) : il n'apparaît pas dans la notification du candidat
        notifications.notify(NotificationType.ENTRETIEN_ANNULE, NotificationService.candidateUser(app), actor.userId(),
                "Entretien annulé", "Poste « " + app.getJob().getTitle() + " », " + when + ".",
                NotificationService.candidateLink(app));
        notifications.notify(NotificationType.ENTRETIEN_ANNULE, i.getParticipants(), actor.userId(),
                "Entretien avec " + NotificationService.candidateName(app) + " annulé", when,
                NotificationService.companyLink(app), null);
        interviewRepository.flush();
        return toView(i);
    }

    /** Entretien encore actif, de cette entreprise, et dans la version vue par le recruteur. */
    private Interview editable(Actor actor, Long applicationId, Long interviewId, Long version) {
        if (!RecruiterApplicationService.canManage(actor)) {
            throw new ForbiddenActionException("Un manager ne peut pas modifier un entretien");
        }
        Application a = applications.findApplication(actor, applicationId);
        Interview i = interviewRepository.findByIdAndApplicationId(interviewId, a.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Entretien introuvable"));
        if (!i.getVersion().equals(version)) {
            throw new ConflictException("L'entretien vient d'être modifié (réponse du candidat ou autre recruteur). "
                    + "Vérifiez la situation avant de recommencer.");
        }
        if (!i.getStatus().isActive()) {
            throw new BusinessException("Cet entretien est déjà " + (i.getStatus() == InterviewStatus.ANNULE ? "annulé" : "terminé"));
        }
        return i;
    }

    // =================== RG9 : conflits d'horaire ===================

    /**
     * Les lignes des participants sont verrouillées jusqu'à la fin de la transaction :
     * deux planifications simultanées pour la même personne passent l'une après l'autre,
     * la seconde voit donc l'entretien créé par la première.
     */
    void ensureNoConflict(Set<User> participants, LocalDateTime start, LocalDateTime end, Long excludeId) {
        List<Long> ids = participants.stream().map(User::getId).sorted().toList();
        userRepository.lockByIds(ids);

        List<Interview> conflicts = interviewRepository.findConflicts(ids, start, end, InterviewStatus.ACTIVE, excludeId);
        if (conflicts.isEmpty()) return;

        Set<Long> wanted = new HashSet<>(ids);
        String details = conflicts.stream()
                .flatMap(c -> c.getParticipants().stream()
                        .filter(u -> wanted.contains(u.getId()))
                        .map(u -> fullName(u) + " a déjà un entretien le " + c.getStartsAt().format(DAY)
                                + " de " + c.getStartsAt().format(HOUR) + " à " + c.getEndsAt().format(HOUR)))
                .distinct()
                .collect(Collectors.joining(" ; "));
        throw new ConflictException("Conflit d'horaire : " + details + ".");
    }

    // =================== Participants ===================

    private Set<User> resolveParticipants(Actor actor, Job job, List<Long> requested) {
        Map<Long, User> allowed = eligible(actor, job).stream().collect(Collectors.toMap(User::getId, u -> u));
        Set<User> result = new LinkedHashSet<>();
        for (Long id : new LinkedHashSet<>(requested)) {
            User u = allowed.get(id);
            if (u == null) {
                throw new BusinessException("Un participant n'est pas un membre actif ayant accès à cette offre");
            }
            result.add(u);
        }
        return result;
    }

    private List<User> eligible(Actor actor, Job job) {
        return userRepository.findByCompanyIdOrderByCreatedAtAsc(actor.companyId()).stream()
                .filter(u -> u.getStatus() == UserStatus.ACTIF)
                .filter(u -> RecruiterApplicationService.canAccess(u, job))
                .toList();
    }

    // =================== Lieu ===================

    private record Place(String location, String meetingUrl) {}

    /** Ne garde que l'information utile au type choisi (lien pour la visio, adresse pour le présentiel). */
    private static Place place(InterviewRequest req) {
        String location = clean(req.location());
        String url = clean(req.meetingUrl());
        return switch (req.type()) {
            case VISIO -> {
                if (url == null) throw new BusinessException("Indiquez le lien de la visioconférence");
                if (!url.startsWith("https://") && !url.startsWith("http://")) {
                    throw new BusinessException("Le lien de visioconférence doit commencer par https://");
                }
                yield new Place(null, url);
            }
            case PRESENTIEL -> {
                if (location == null) throw new BusinessException("Indiquez le lieu de l'entretien");
                yield new Place(location, null);
            }
            case TELEPHONE -> new Place(location, null);   // facultatif : numéro à appeler
        };
    }

    // =================== Outils ===================

    static InterviewView toView(Interview i) {
        User author = i.getCreatedBy();
        return new InterviewView(i.getId(), i.getVersion(), i.getApplication().getId(), i.getInterviewType(), i.getStatus(),
                i.getStartsAt(), i.getDurationMinutes(), i.getEndsAt(), i.getLocation(), i.getMeetingUrl(),
                i.getCandidateMessage(),
                i.getParticipants().stream().map(u -> new PersonRef(u.getId(), fullName(u))).toList(),
                i.getCandidateResponse(), i.getCandidateComment(), i.getCandidateProposedAt(), i.getRespondedAt(),
                i.getCancelReason(),
                author == null ? "Ancien membre" : fullName(author), i.getCreatedAt(), noActiveParticipant(i));
    }

    /** Aucun participant n'est encore membre actif : personne ne peut témoigner de l'entretien. */
    static boolean noActiveParticipant(Interview i) {
        return i.getParticipants().stream().noneMatch(u -> u.getStatus() == UserStatus.ACTIF);
    }

    private static String fullName(User u) {
        return u.getFirstName() + " " + u.getLastName();
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
