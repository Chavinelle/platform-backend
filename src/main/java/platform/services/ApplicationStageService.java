package platform.services;

import platform.enums.AuditAction;
import platform.enums.NotificationType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.request.BulkMoveRequest;
import platform.dto.request.MoveStageRequest;
import platform.dto.response.BulkMoveResponse;
import platform.dto.response.CandidateMessageResponse;
import platform.dto.response.RecruiterApplicationDetail;
import platform.entities.Application;
import platform.entities.ApplicationHistory;
import platform.entities.Job;
import platform.entities.PipelineStage;
import platform.enums.ApplicationStatus;
import platform.enums.StageKind;
import platform.exception.BusinessException;
import platform.exception.ConflictException;
import platform.exception.ForbiddenActionException;
import platform.repositories.ApplicationHistoryRepository;
import platform.repositories.ApplicationRepository;
import platform.repositories.PipelineStageRepository;
import platform.repositories.UserRepository;
import platform.security.Actor;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Fait avancer les candidatures dans le pipeline de leur offre (RG5 : chaque changement est historisé). */
@Service
@RequiredArgsConstructor
public class ApplicationStageService {

    private final RecruiterApplicationService applications;
    private final AuditService audit;
    private final NotificationService notifications;
    private final ApplicationRepository applicationRepository;
    private final PipelineStageRepository stageRepository;
    private final ApplicationHistoryRepository historyRepository;
    private final UserRepository userRepository;
    private final RejectionMessageService rejectionMessages;

    // =================== Une candidature ===================

    @Transactional
    public RecruiterApplicationDetail move(Actor actor, Long applicationId, MoveStageRequest req) {
        ensureCanManage(actor);
        Application a = applications.findApplication(actor, applicationId);
        Long fromId = a.getStage() == null ? null : a.getStage().getId();
        if (req.expectedStageId() != null && !req.expectedStageId().equals(fromId)) {
            throw new ConflictException("Cette candidature a été déplacée entre-temps. Actualisez la page.");
        }

        PipelineStage to = stageOf(a.getJob(), req.stageId());
        String reason = requireReason(to, req.reason());
        String problem = whyNotMovable(a, to);
        if (problem != null) throw new BusinessException(problem);

        apply(actor, a, to, reason, messageFor(a.getJob(), to, req.notifyCandidate(), req.candidateMessage()));
        return applications.get(actor, applicationId);
    }

    /** Message de rejet proposé par défaut, que le recruteur peut modifier avant l'envoi. */
    @Transactional(readOnly = true)
    public CandidateMessageResponse rejectionPreview(Actor actor, Long applicationId) {
        return rejectionMessages.defaultMessage(applications.findApplication(actor, applicationId));
    }

    // =================== Plusieurs candidatures ===================

    /**
     * Déplace plusieurs candidatures d'une même offre. Chacune est traitée indépendamment :
     * une candidature retirée ou déjà à l'étape est signalée, sans bloquer les autres.
     */
    @Transactional
    public BulkMoveResponse bulkMove(Actor actor, Long jobId, BulkMoveRequest req) {
        ensureCanManage(actor);
        Job job = applications.findJob(actor, jobId);
        PipelineStage to = stageOf(job, req.stageId());
        String reason = requireReason(to, req.reason());
        String message = messageFor(job, to, req.notifyCandidate(), req.candidateMessage());

        List<Long> ids = req.applicationIds().stream().distinct().toList();
        Map<Long, Application> found = applicationRepository.findAllById(ids).stream()
                .filter(a -> a.getJob().getId().equals(job.getId()))          // RG3 : uniquement cette offre
                .collect(Collectors.toMap(Application::getId, Function.identity()));

        int moved = 0;
        List<BulkMoveResponse.Failure> failures = new ArrayList<>();
        for (Long id : ids) {
            Application a = found.get(id);
            if (a == null) {
                failures.add(new BulkMoveResponse.Failure(id, null, "Candidature introuvable pour cette offre"));
                continue;
            }
            String problem = whyNotMovable(a, to);
            if (problem != null) {
                failures.add(new BulkMoveResponse.Failure(id, candidateName(a), problem));
                continue;
            }
            apply(actor, a, to, reason, message);
            moved++;
        }
        return new BulkMoveResponse(moved, failures);
    }

    /** Modèle de message pour un rejet groupé (variables {prénom}, {nom} remplacées pour chacun). */
    @Transactional(readOnly = true)
    public CandidateMessageResponse rejectionTemplate(Actor actor, Long jobId) {
        return rejectionMessages.defaultTemplate(applications.findJob(actor, jobId));
    }

    // =================== Règles communes ===================

    private static void ensureCanManage(Actor actor) {
        if (!RecruiterApplicationService.canManage(actor)) {
            throw new ForbiddenActionException("Un manager ne peut pas déplacer une candidature");
        }
    }

    private PipelineStage stageOf(Job job, Long stageId) {
        return stageRepository.findByIdAndJobId(stageId, job.getId())
                .orElseThrow(() -> new BusinessException("Cette étape ne fait pas partie du pipeline de l'offre"));
    }

    private static String requireReason(PipelineStage to, String raw) {
        String reason = raw == null || raw.isBlank() ? null : raw.trim();
        if (to.getKind() == StageKind.REJET && reason == null) {
            throw new BusinessException("Indiquez le motif du rejet");
        }
        return reason;
    }

    /** null si la candidature peut être déplacée vers cette étape, sinon la raison du refus. */
    private static String whyNotMovable(Application a, PipelineStage to) {
        if (a.getStatus() == ApplicationStatus.RETIREE) {
            return "Le candidat a retiré sa candidature : elle ne peut plus être déplacée";
        }
        if (a.getStage() != null && Objects.equals(a.getStage().getId(), to.getId())) {
            return "La candidature est déjà à l'étape « " + to.getName() + " »";
        }
        return null;
    }

    /** RG6 : un rejet prévient le candidat, sauf si le recruteur le désactive explicitement. */
    private String messageFor(Job job, PipelineStage to, Boolean notify, String custom) {
        if (to.getKind() != StageKind.REJET || Boolean.FALSE.equals(notify)) return null;
        return custom == null || custom.isBlank() ? rejectionMessages.defaultBody(job) : custom.trim();
    }

    private void apply(Actor actor, Application a, PipelineStage to, String reason, String messageTemplate) {
        PipelineStage from = a.getStage();
        String candidateMessage = messageTemplate == null ? null : rejectionMessages.render(messageTemplate, a);

        ApplicationStatus fromStatus = a.getStatus();
        ApplicationStatus toStatus = statusFor(to.getKind());
        a.setStage(to);
        a.setStatus(toStatus);

        ApplicationHistory h = new ApplicationHistory();
        h.setApplication(a);
        h.setFromStageName(from == null ? null : from.getName());
        h.setToStageName(to.getName());
        h.setFromStatus(fromStatus);
        h.setToStatus(toStatus);
        h.setAuthor(userRepository.getReferenceById(actor.userId()));
        h.setReason(reason);
        h.setCandidateMessage(candidateMessage);
        historyRepository.save(h);
        if (toStatus == ApplicationStatus.REJETEE) {
            audit.record(AuditAction.CANDIDATURE_REJET, "APPLICATION", a.getId(), a.getJob().getCompany().getId(),
                    "Offre n° " + a.getJob().getId() + (messageTemplate == null ? ", sans message au candidat" : ", candidat prévenu"));
        }
        notifyCandidate(actor, a, to, toStatus, messageTemplate != null);

        if (candidateMessage != null) {
            rejectionMessages.sendAfterCommit(a, candidateMessage);
        }
    }

    /**
     * Le candidat voit déjà le nom des étapes dans son historique. Un rejet sans message (désactivé
     * explicitement par le recruteur, RG6) ne le notifie pas non plus dans l'application.
     */
    private void notifyCandidate(Actor actor, Application a, PipelineStage to, ApplicationStatus status, boolean rejectionMessage) {
        if (status == ApplicationStatus.REJETEE && !rejectionMessage) return;
        String job = a.getJob().getTitle();
        String title = switch (status) {
            case REJETEE -> "Votre candidature n'a pas été retenue";
            case EMBAUCHEE -> "Bonne nouvelle pour votre candidature";
            default -> "Votre candidature avance";
        };
        String body = status == ApplicationStatus.REJETEE
                ? "Poste « " + job + " ». Consultez le message de l'entreprise."
                : "Poste « " + job + " » : étape « " + to.getName() + " ».";
        notifications.notify(NotificationType.CANDIDATURE_ETAPE, NotificationService.candidateUser(a), actor.userId(),
                title, body, NotificationService.candidateLink(a));
    }

    private static String candidateName(Application a) {
        return a.getCandidate().getFirstName() + " " + a.getCandidate().getLastName();
    }

    /** Le statut suit le type d'étape : il n'est jamais choisi librement. */
    static ApplicationStatus statusFor(StageKind kind) {
        return switch (kind) {
            case ENTREE -> ApplicationStatus.RECUE;
            case STANDARD -> ApplicationStatus.EN_COURS;
            case EMBAUCHE -> ApplicationStatus.EMBAUCHEE;
            case REJET -> ApplicationStatus.REJETEE;
        };
    }
}
