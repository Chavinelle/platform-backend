package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.EvaluationCreateRequest;
import platform.dto.request.EvaluationSaveRequest;
import platform.dto.response.EvaluationView;
import platform.dto.response.EvaluationsResponse;
import platform.security.Actor;
import platform.security.CustomUserDetails;
import platform.services.EvaluationService;

@RestController
@RequestMapping("/api/company/applications/{applicationId}/evaluations")
@RequiredArgsConstructor
public class EvaluationController {

    private final EvaluationService service;

    /** Mes évaluations et, selon RG10, celles des autres et le score global. */
    @GetMapping
    public EvaluationsResponse list(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId) {
        return service.list(Actor.of(u), applicationId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EvaluationView create(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId,
                                 @RequestBody EvaluationCreateRequest request) {
        return service.create(Actor.of(u), applicationId, request);
    }

    @PutMapping("/{evaluationId}")
    public EvaluationView saveDraft(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId,
                                    @PathVariable Long evaluationId, @Valid @RequestBody EvaluationSaveRequest request) {
        return service.saveDraft(Actor.of(u), applicationId, evaluationId, request);
    }

    /** Soumission définitive : toutes les notes et l'avis sont obligatoires. */
    @PostMapping("/{evaluationId}/submit")
    public EvaluationView submit(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId,
                                 @PathVariable Long evaluationId, @Valid @RequestBody EvaluationSaveRequest request) {
        return service.submit(Actor.of(u), applicationId, evaluationId, request);
    }

    @DeleteMapping("/{evaluationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDraft(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId,
                            @PathVariable Long evaluationId) {
        service.deleteDraft(Actor.of(u), applicationId, evaluationId);
    }
}
