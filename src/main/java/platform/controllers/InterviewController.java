package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.InterviewCancelRequest;
import platform.dto.request.InterviewOutcomeRequest;
import platform.dto.request.InterviewParticipantsRequest;
import platform.dto.request.InterviewReportRequest;
import platform.dto.request.InterviewRequest;
import platform.dto.request.InterviewRescheduleRequest;
import platform.dto.response.InterviewReportsResponse;
import platform.dto.response.InterviewView;
import platform.dto.response.PersonRef;
import platform.security.Actor;
import platform.security.CustomUserDetails;
import platform.services.InterviewReportService;
import platform.services.InterviewService;

import java.util.List;

@RestController
@RequestMapping("/api/company/applications/{applicationId}/interviews")
@RequiredArgsConstructor
public class InterviewController {

    private final InterviewService service;
    private final InterviewReportService reportService;

    @GetMapping
    public List<InterviewView> list(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId) {
        return service.list(Actor.of(u), applicationId);
    }

    /** Membres que l'on peut ajouter comme participants. */
    @GetMapping("/participants")
    public List<PersonRef> participants(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId) {
        return service.participantOptions(Actor.of(u), applicationId);
    }

    /** 409 si un participant a déjà un entretien sur ce créneau (RG9). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public InterviewView create(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId,
                                @Valid @RequestBody InterviewRequest request) {
        return service.create(Actor.of(u), applicationId, request);
    }

    /** 409 si l'entretien a changé depuis son affichage, ou en cas de conflit d'horaire (RG9). */
    @PutMapping("/{interviewId}/schedule")
    public InterviewView reschedule(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId,
                                    @PathVariable Long interviewId, @Valid @RequestBody InterviewRescheduleRequest request) {
        return service.reschedule(Actor.of(u), applicationId, interviewId, request);
    }

    /** Équipe de l'entretien seule (créneau et candidat inchangés). 409 si conflit d'horaire pour une personne ajoutée. */
    @PutMapping("/{interviewId}/participants")
    public InterviewView updateParticipants(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId,
                                            @PathVariable Long interviewId,
                                            @Valid @RequestBody InterviewParticipantsRequest request) {
        return service.updateParticipants(Actor.of(u), applicationId, interviewId, request);
    }

    @PostMapping("/{interviewId}/cancel")
    public InterviewView cancel(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId,
                                @PathVariable Long interviewId, @Valid @RequestBody InterviewCancelRequest request) {
        return service.cancel(Actor.of(u), applicationId, interviewId, request);
    }

    /** Entretien passé : réalisé ou absent (RH ou participant). */
    @PostMapping("/{interviewId}/outcome")
    public InterviewView outcome(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId,
                                 @PathVariable Long interviewId, @Valid @RequestBody InterviewOutcomeRequest request) {
        return reportService.setOutcome(Actor.of(u), applicationId, interviewId, request);
    }

    /** Comptes rendus visibles par l'utilisateur (RG10). */
    @GetMapping("/{interviewId}/reports")
    public InterviewReportsResponse reports(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId,
                                            @PathVariable Long interviewId) {
        return reportService.list(Actor.of(u), applicationId, interviewId);
    }

    /** Crée ou modifie son propre compte rendu (participants, entretien réalisé). */
    @PutMapping("/{interviewId}/reports/mine")
    public InterviewReportsResponse saveReport(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId,
                                               @PathVariable Long interviewId, @Valid @RequestBody InterviewReportRequest request) {
        return reportService.saveMine(Actor.of(u), applicationId, interviewId, request);
    }
}
