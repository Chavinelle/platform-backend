package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.ApplyRequest;
import platform.dto.response.ApplicationFormResponse;
import platform.dto.response.ApplicationSummaryResponse;
import platform.security.CustomUserDetails;
import platform.services.ApplicationService;

@RestController
@RequestMapping("/api/candidate/jobs/{jobId}")
@RequiredArgsConstructor
public class CandidateApplicationController {

    private final ApplicationService service;

    @GetMapping("/application-form")
    public ApplicationFormResponse form(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long jobId) {
        return service.getForm(u.getId(), jobId);
    }

    @PostMapping("/applications")
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationSummaryResponse apply(@AuthenticationPrincipal CustomUserDetails u,
                                            @PathVariable Long jobId,
                                            @Valid @RequestBody ApplyRequest request) {
        return service.apply(u.getId(), jobId, request);
    }
}