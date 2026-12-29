package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.request.InterviewOutcomeRequest;
import platform.dto.request.InterviewReportRequest;
import platform.dto.response.InterviewReportView;
import platform.dto.response.InterviewReportsResponse;
import platform.dto.response.InterviewView;
import platform.entities.Application;
import platform.entities.Interview;
import platform.entities.InterviewReport;
import platform.entities.User;
import platform.enums.InterviewStatus;
import platform.exception.BusinessException;
import platform.exception.ConflictException;
import platform.exception.ForbiddenActionException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.InterviewReportRepository;
import platform.repositories.InterviewRepository;
import platform.repositories.UserRepository;
import platform.security.Actor;

import java.util.List;
import java.util.Optional;

/**
 * Issue et compte rendu d'entretien (6.8).
 * <ul>
 *   <li>Une fois l'heure passée, un RH ou un participant marque l'entretien « réalisé » ou « absent ».</li>
 *   <li>Chaque participant rédige son compte rendu (avis + texte) sur un entretien réalisé.</li>
 *   <li>RG10 : un participant ne voit les comptes rendus des autres qu'après avoir rendu le sien.
 *       Les autres membres ayant accès à la candidature (RH) voient tout.</li>
 *   <li>RG7 : rien de tout cela n'est visible du candidat.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class InterviewReportService {

    private final RecruiterApplicationService applications;
    private final InterviewRepository interviewRepository;
    private final InterviewReportRepository reportRepository;
    private final UserRepository userRepository;
    private final AppClock clock;

    // =================== Issue de l'entretien ===================

    @Transactional
    public InterviewView setOutcome(Actor actor, Long applicationId, Long interviewId, InterviewOutcomeRequest req) {
        if (req.outcome() != InterviewStatus.REALISE && req.outcome() != InterviewStatus.ABSENT) {
            throw new BusinessException("Issue invalide : réalisé ou absent");
        }
        Interview i = find(actor, applicationId, interviewId);
        // seuls ceux qui y étaient peuvent dire s'il a eu lieu ; les RH ne prennent le relais
        // que si plus aucun participant n'est actif
        boolean fallback = RecruiterApplicationService.canManage(actor) && InterviewService.noActiveParticipant(i);
        if (!isParticipant(i, actor.userId()) && !fallback) {
            throw new ForbiddenActionException("Seuls les participants de l'entretien peuvent indiquer s'il a eu lieu");
        }
        if (!i.getVersion().equals(req.version())) {
            throw new ConflictException("L'entretien vient d'être modifié. Vérifiez la situation avant de recommencer.");
        }
        boolean closedOutcome = i.getStatus() == InterviewStatus.REALISE || i.getStatus() == InterviewStatus.ABSENT;
        if (!i.getStatus().isActive() && !closedOutcome) {
            throw new BusinessException("Un entretien annulé ne peut pas être marqué comme réalisé");
        }
        if (i.getStartsAt().isAfter(clock.now())) {
            throw new BusinessException("L'entretien n'a pas encore commencé");
        }
        if (req.outcome() == InterviewStatus.ABSENT && !reportRepository.findByInterviewIdOrderByCreatedAtAsc(i.getId()).isEmpty()) {
            throw new BusinessException("Des comptes rendus existent déjà : l'entretien a eu lieu");
        }
        i.setStatus(req.outcome());                    // réalisé ↔ absent : correction possible
        interviewRepository.flush();
        return InterviewService.toView(i);
    }

    // =================== Comptes rendus ===================

    @Transactional(readOnly = true)
    public InterviewReportsResponse list(Actor actor, Long applicationId, Long interviewId) {
        Interview i = find(actor, applicationId, interviewId);
        return response(i, actor);
    }

    /** Crée ou met à jour le compte rendu de l'utilisateur. */
    @Transactional
    public InterviewReportsResponse saveMine(Actor actor, Long applicationId, Long interviewId, InterviewReportRequest req) {
        Interview i = find(actor, applicationId, interviewId);
        if (!isParticipant(i, actor.userId())) {
            throw new ForbiddenActionException("Seuls les participants rédigent un compte rendu");
        }
        if (i.getStatus() != InterviewStatus.REALISE) {
            throw new BusinessException("Marquez d'abord l'entretien comme réalisé");
        }
        InterviewReport r = reportRepository.findByInterviewIdAndAuthorId(i.getId(), actor.userId())
                .orElseGet(() -> {
                    InterviewReport n = new InterviewReport();
                    n.setInterview(i);
                    n.setAuthor(userRepository.getReferenceById(actor.userId()));
                    return n;
                });
        r.setOpinion(req.opinion());
        r.setContent(req.content().trim());
        try {
            reportRepository.saveAndFlush(r);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Votre compte rendu vient d'être enregistré depuis un autre onglet. Rechargez la page.");
        }
        return response(i, actor);
    }

    // =================== RG10 ===================

    private InterviewReportsResponse response(Interview i, Actor actor) {
        List<InterviewReport> all = reportRepository.findByInterviewIdOrderByCreatedAtAsc(i.getId());
        Optional<InterviewReport> mine = all.stream().filter(r -> isAuthor(r, actor.userId())).findFirst();
        List<InterviewReport> others = all.stream().filter(r -> !isAuthor(r, actor.userId())).toList();

        boolean participant = isParticipant(i, actor.userId());
        boolean hidden = participant && mine.isEmpty();          // RG10 : pas encore rendu le sien
        return new InterviewReportsResponse(
                mine.map(r -> toView(r, true)).orElse(null),
                hidden ? List.of() : others.stream().map(r -> toView(r, false)).toList(),
                hidden ? others.size() : 0,
                participant && i.getStatus() == InterviewStatus.REALISE);
    }

    // =================== Outils ===================

    private Interview find(Actor actor, Long applicationId, Long interviewId) {
        Application a = applications.findApplication(actor, applicationId);
        return interviewRepository.findByIdAndApplicationId(interviewId, a.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Entretien introuvable"));
    }

    private static boolean isParticipant(Interview i, Long userId) {
        return i.getParticipants().stream().anyMatch(u -> u.getId().equals(userId));
    }

    private static boolean isAuthor(InterviewReport r, Long userId) {
        return r.getAuthor() != null && r.getAuthor().getId().equals(userId);
    }

    private static InterviewReportView toView(InterviewReport r, boolean mine) {
        User a = r.getAuthor();
        return new InterviewReportView(r.getId(), a == null ? "Ancien membre" : a.getFirstName() + " " + a.getLastName(),
                r.getOpinion(), r.getContent(), r.getCreatedAt(), r.getUpdatedAt(), mine);
    }
}
