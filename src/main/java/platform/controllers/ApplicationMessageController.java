package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.BulkMessagePreviewRequest;
import platform.dto.request.BulkMessageRequest;
import platform.dto.request.MessageRequest;
import platform.dto.response.BulkMessageResponse;
import platform.dto.response.MessageThread;
import platform.security.Actor;
import platform.security.CustomUserDetails;
import platform.services.ApplicationMessageService;

/** Messagerie par candidature : côté entreprise et côté candidat (lire le fil le marque comme lu). */
@RestController
@RequiredArgsConstructor
public class ApplicationMessageController {

    private final ApplicationMessageService service;

    @GetMapping("/api/company/applications/{id}/messages")
    public MessageThread companyThread(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return service.companyThread(Actor.of(u), id);
    }

    @PostMapping("/api/company/applications/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageThread companySend(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id,
                                     @Valid @RequestBody MessageRequest request) {
        return service.companySend(Actor.of(u), id, request);
    }

    @GetMapping("/api/candidate/applications/{id}/messages")
    public MessageThread candidateThread(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return service.candidateThread(u.getId(), id);
    }

    @PostMapping("/api/candidate/applications/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageThread candidateSend(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id,
                                       @Valid @RequestBody MessageRequest request) {
        return service.candidateSend(u.getId(), id, request);
    }

    /** Même message à plusieurs candidatures de l'offre (variables remplacées pour chacun). */
    @PostMapping("/api/company/jobs/{jobId}/applications/bulk-message")
    public BulkMessageResponse bulkSend(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long jobId,
                                        @Valid @RequestBody BulkMessageRequest request) {
        return service.bulkSend(Actor.of(u), jobId, request);
    }

    @PostMapping("/api/company/jobs/{jobId}/applications/bulk-message/preview")
    public ApplicationMessageService.MessagePreview bulkPreview(@AuthenticationPrincipal CustomUserDetails u,
                                                                @PathVariable Long jobId,
                                                                @Valid @RequestBody BulkMessagePreviewRequest request) {
        return service.bulkPreview(Actor.of(u), jobId, request.applicationId(), request.body());
    }
}
