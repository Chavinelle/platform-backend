package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.GradeAnswerRequest;
import platform.dto.request.SendTestRequest;
import platform.dto.response.TestAttemptDetail;
import platform.dto.response.TestAttemptView;
import platform.security.Actor;
import platform.security.CustomUserDetails;
import platform.services.TestAttemptService;

import java.util.List;

/** Tests envoyés à un candidat, depuis sa fiche candidature. */
@RestController
@RequestMapping("/api/company/applications/{applicationId}/tests")
@RequiredArgsConstructor
public class TestAttemptController {

    private final TestAttemptService service;

    @GetMapping
    public List<TestAttemptView> list(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId) {
        return service.list(Actor.of(u), applicationId);
    }

    /** Envoie le lien unique au candidat par e-mail. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TestAttemptView send(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId,
                                @Valid @RequestBody SendTestRequest request) {
        return service.send(Actor.of(u), applicationId, request);
    }

    /** Annule un envoi pas encore commencé. */
    @DeleteMapping("/{attemptId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId,
                       @PathVariable Long attemptId) {
        service.cancel(Actor.of(u), applicationId, attemptId);
    }

    /** Réponses du candidat et bonnes réponses, une fois le test remis. */
    @GetMapping("/{attemptId}")
    public TestAttemptDetail detail(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId,
                                    @PathVariable Long attemptId) {
        return service.detail(Actor.of(u), applicationId, attemptId);
    }

    /** Note d'une question ouverte ou d'un exercice de code. */
    @PutMapping("/{attemptId}/answers/{answerId}/grade")
    public TestAttemptDetail grade(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId,
                                   @PathVariable Long attemptId, @PathVariable Long answerId,
                                   @Valid @RequestBody GradeAnswerRequest request) {
        return service.grade(Actor.of(u), applicationId, attemptId, answerId, request);
    }
}
