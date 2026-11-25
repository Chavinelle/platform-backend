package platform.controllers;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.response.ApplicationComparison;
import platform.security.Actor;
import platform.security.CustomUserDetails;
import platform.services.ApplicationComparisonService;

import java.util.List;

/** Comparaison côte à côte de 2 à 4 candidats d'une offre (RG10 appliquée candidat par candidat). */
@RestController
@RequestMapping("/api/company/jobs/{jobId}/applications/compare")
@RequiredArgsConstructor
public class ApplicationComparisonController {

    private final ApplicationComparisonService service;

    /** {@code ids} : identifiants des candidatures, ex. {@code ?ids=12,15,19}. */
    @GetMapping
    public ApplicationComparison compare(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long jobId,
                                         @RequestParam List<Long> ids) {
        return service.compare(Actor.of(u), jobId, ids);
    }
}
