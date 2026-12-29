package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.response.CalendarInterview;
import platform.dto.response.CandidateCalendarItem;
import platform.dto.response.PersonRef;
import platform.entities.CandidateProfile;
import platform.entities.Interview;
import platform.entities.User;
import platform.enums.UserStatus;
import platform.exception.BusinessException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.CandidateProfileRepository;
import platform.repositories.InterviewRepository;
import platform.repositories.UserRepository;
import platform.security.Actor;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * Agenda des entretiens (6.6), pour une période donnée (jour, semaine ou mois affiché).
 * RH / recruteurs : toute l'entreprise, ou un membre précis. Manager : uniquement ses propres entretiens.
 * Candidat : ses entretiens, toutes candidatures confondues.
 */
@Service
@RequiredArgsConstructor
public class InterviewCalendarService {

    /** Une vue mois avec ses jours débordants fait au plus 6 semaines. */
    private static final Duration MAX_RANGE = Duration.ofDays(62);

    private final InterviewRepository interviewRepository;
    private final UserRepository userRepository;
    private final CandidateProfileRepository profileRepository;

    @Transactional(readOnly = true)
    public List<CalendarInterview> forCompany(Actor actor, LocalDateTime from, LocalDateTime to, Long memberId) {
        checkRange(from, to);
        Long member = actor.isManager() ? actor.userId() : memberId;
        List<Interview> found = member == null
                ? interviewRepository.findForCompany(actor.companyId(), from, to)
                : interviewRepository.findForMember(actor.companyId(), member, from, to);
        // hors administrateur : entretiens des offres de son équipe, et ceux auxquels on participe
        return found.stream()
                .filter(i -> RecruiterApplicationService.visibleTo(actor, i.getApplication().getJob())
                        || i.getParticipants().stream().anyMatch(u -> u.getId().equals(actor.userId())))
                .map(InterviewCalendarService::toCompanyView).toList();
    }

    /** Membres proposés dans le filtre de l'agenda (un manager ne voit que lui-même). */
    @Transactional(readOnly = true)
    public List<PersonRef> members(Actor actor) {
        return userRepository.findByCompanyIdOrderByCreatedAtAsc(actor.companyId()).stream()
                .filter(u -> u.getStatus() == UserStatus.ACTIF)
                .filter(u -> !actor.isManager() || u.getId().equals(actor.userId()))
                .map(u -> new PersonRef(u.getId(), fullName(u)))
                .sorted(Comparator.comparing(PersonRef::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CandidateCalendarItem> forCandidate(Long userId, LocalDateTime from, LocalDateTime to) {
        checkRange(from, to);
        CandidateProfile profile = profileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profil candidat introuvable"));
        return interviewRepository.findForCandidate(profile.getId(), from, to).stream()
                .map(i -> new CandidateCalendarItem(i.getId(), i.getApplication().getId(),
                        i.getApplication().getJob().getTitle(), i.getApplication().getJob().getCompany().getName(),
                        i.getInterviewType(), i.getStatus(), i.getStartsAt(), i.getEndsAt(), i.getDurationMinutes(),
                        i.getLocation(), i.getMeetingUrl()))
                .toList();
    }

    // =================== Outils ===================

    private static void checkRange(LocalDateTime from, LocalDateTime to) {
        if (!to.isAfter(from)) {
            throw new BusinessException("La fin de la période doit être après son début");
        }
        if (Duration.between(from, to).compareTo(MAX_RANGE) > 0) {
            throw new BusinessException("Période trop longue (62 jours maximum)");
        }
    }

    private static CalendarInterview toCompanyView(Interview i) {
        CandidateProfile c = i.getApplication().getCandidate();
        return new CalendarInterview(i.getId(), i.getApplication().getId(),
                c.getFirstName() + " " + c.getLastName(), i.getApplication().getJob().getTitle(),
                i.getInterviewType(), i.getStatus(), i.getStartsAt(), i.getEndsAt(), i.getDurationMinutes(),
                i.getLocation(), i.getMeetingUrl(),
                i.getParticipants().stream().map(u -> new PersonRef(u.getId(), fullName(u))).toList());
    }

    private static String fullName(User u) {
        return u.getFirstName() + " " + u.getLastName();
    }
}
