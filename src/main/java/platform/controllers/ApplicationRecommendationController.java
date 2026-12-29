package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.RecommendationRequest;
import platform.dto.response.RecommendationResponse;
import platform.security.Actor;
import platform.security.CustomUserDetails;
import platform.services.ApplicationRecommendationService;

/** Recommandation d'un manager (retenir / ne pas retenir) : lue par toute l'équipe, donnée par un manager. */
@RestController
@RequestMapping("/api/company/applications/{applicationId}/recommendation")
@RequiredArgsConstructor
public class ApplicationRecommendationController {

    private final ApplicationRecommendationService service;

    @GetMapping
    public RecommendationResponse get(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId) {
        return service.get(Actor.of(u), applicationId);
    }

    /** Donne ou change sa recommandation. */
    @PutMapping
    public RecommendationResponse recommend(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId,
                                            @Valid @RequestBody RecommendationRequest request) {
        return service.recommend(Actor.of(u), applicationId, request);
    }

    /** Retire sa recommandation. */
    @DeleteMapping
    public RecommendationResponse withdraw(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId) {
        return service.withdraw(Actor.of(u), applicationId);
    }
}
