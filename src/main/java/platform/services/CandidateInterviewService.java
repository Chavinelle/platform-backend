package platform.services;

import platform.enums.NotificationType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.request.InterviewAnswerRequest;
import platform.dto.response.CandidateInterviewView;
import platform.entities.Application;
import platform.entities.Interview;
import platform.enums.ApplicationStatus;
import platform.enums.InterviewResponse;
import platform.enums.InterviewStatus;
import platform.exception.BusinessException;
import platform.exception.ConflictException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.InterviewRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Entretiens côté candidat (6.4) : consultation et réponse à l'invitation.
 * <ul>
 *   <li>Accepter : l'entretien est confirmé.</li>
 *   <li>Refuser : l'entretien est annulé et libère le créneau des participants (réponse définitive).</li>
 *   <li>Autre créneau : l'entretien reste proposé ; le recruteur peut le reporter (6.5).</li>
 * </ul>
 * Le candidat peut changer d'avis jusqu'au début de l'entretien (sauf après un refus).
 */
@Service
@RequiredArgsConstructor
public class CandidateInterviewService {

    private final MyApplicationService myApplications;
    private final NotificationService notifications;
    private final InterviewRepository interviewRepository;
    private final InterviewMailer mailer;
    private final AppClock clock;

    @Transactional(readOnly = true)
    public List<CandidateInterviewView> list(Long userId, Long applicationId) {
        Application a = myApplications.findOwned(userId, applicationId);
        LocalDateTime now = clock.now();
        return interviewRepository.findByApplicationIdOrderByStartsAtAsc(a.getId()).stream()
                .map(i -> toView(i, canRespond(i, a, now))).toList();
    }

    @Transactional
    public CandidateInterviewView respond(Long userId, Long applicationId, Long interviewId, InterviewAnswerRequest req) {
        Application a = myApplications.findOwned(userId, applicationId);
        Interview i = interviewRepository.findByIdAndApplicationId(interviewId, a.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Entretien introuvable"));
        LocalDateTime now = clock.now();
        if (!i.getVersion().equals(req.version())) {
            throw new ConflictException("L'entreprise vient de modifier cet entretien. Vérifiez le nouveau créneau avant de répondre.");
        }
        if (!canRespond(i, a, now)) {
            throw new BusinessException("Cet entretien n'attend plus de réponse");
        }

        String comment = clean(req.comment());
        LocalDateTime proposedAt = null;
        if (req.response() == InterviewResponse.AUTRE_CRENEAU) {
            if (req.proposedAt() == null) {
                throw new BusinessException("Indiquez le créneau que vous proposez");
            }
            if (!req.proposedAt().isAfter(now)) {
                throw new BusinessException("Le créneau proposé doit être dans le futur");
            }
            proposedAt = req.proposedAt();
        }

        // même réponse renvoyée (double clic, rechargement) : rien ne change, aucun e-mail
        if (req.response() == i.getCandidateResponse()
                && Objects.equals(comment, i.getCandidateComment())
                && Objects.equals(proposedAt, i.getCandidateProposedAt())) {
            return toView(i, true);
        }

        i.setCandidateResponse(req.response());
        i.setCandidateComment(comment);
        i.setCandidateProposedAt(proposedAt);
        i.setRespondedAt(now);
        switch (req.response()) {
            case ACCEPTE -> i.setStatus(InterviewStatus.CONFIRME);
            case AUTRE_CRENEAU -> i.setStatus(InterviewStatus.PROPOSE);
            case REFUSE -> {
                i.setStatus(InterviewStatus.ANNULE);
                i.setIcsSequence(i.getIcsSequence() + 1);   // l'événement sera retiré des agendas
            }
        }
        mailer.sendCandidateResponse(i);
        java.util.Set<platform.entities.User> team = new java.util.LinkedHashSet<>(i.getParticipants());
        if (i.getCreatedBy() != null) team.add(i.getCreatedBy());
        String verb = switch (req.response()) {
            case ACCEPTE -> " a accepté l'entretien";
            case REFUSE -> " a refusé l'entretien";
            case AUTRE_CRENEAU -> " propose un autre créneau";
        };
        notifications.notify(NotificationType.ENTRETIEN_REPONSE, team, userId,
                NotificationService.candidateName(a) + verb, NotificationService.when(i.getStartsAt()),
                NotificationService.companyLink(a), null);
        interviewRepository.flush();                  // version à jour dans la réponse
        return toView(i, canRespond(i, a, now));
    }

    // =================== Outils ===================

    /** Entretien encore actif, pas encore commencé, candidature toujours en cours. */
    private static boolean canRespond(Interview i, Application a, LocalDateTime now) {
        return i.getStatus().isActive()
                && i.getStartsAt().isAfter(now)
                && a.getStatus() != ApplicationStatus.RETIREE
                && a.getStatus() != ApplicationStatus.REJETEE;
    }

    private static CandidateInterviewView toView(Interview i, boolean canRespond) {
        return new CandidateInterviewView(i.getId(), i.getVersion(), i.getInterviewType(), i.getStatus(), i.getStartsAt(),
                i.getDurationMinutes(), i.getEndsAt(), i.getLocation(), i.getMeetingUrl(), i.getCandidateMessage(),
                i.getCandidateResponse(), i.getCandidateComment(), i.getCandidateProposedAt(), i.getRespondedAt(),
                canRespond);
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
