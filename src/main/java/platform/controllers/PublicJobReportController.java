package platform.controllers;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.JobReportRequest;
import platform.security.CustomUserDetails;
import platform.services.JobReportService;

/** Signalement d'une offre publique : ouvert à tous (un compte n'est pas nécessaire). */
@RestController
@RequiredArgsConstructor
public class PublicJobReportController {

    private final JobReportService service;

    @PostMapping("/api/public/jobs/{id}/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public void report(@PathVariable Long id, @Valid @RequestBody JobReportRequest request, HttpServletRequest http,
                       @AuthenticationPrincipal CustomUserDetails u) {
        service.report(id, request, http.getRemoteAddr(), u == null ? null : u.getId());
    }
}
