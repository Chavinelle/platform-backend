package platform.controllers;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import platform.dto.response.CandidateDashboard;
import platform.security.CustomUserDetails;
import platform.services.CandidateDashboardService;

/** Tableau de bord du candidat connecté. */
@RestController
@RequiredArgsConstructor
public class CandidateDashboardController {

    private final CandidateDashboardService service;

    @GetMapping("/api/candidate/dashboard")
    public CandidateDashboard dashboard(@AuthenticationPrincipal CustomUserDetails u) {
        return service.get(u.getId());
    }
}
