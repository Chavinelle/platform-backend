package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.UpdateProfileRequest;
import platform.dto.request.UpdateVisibilityRequest;
import platform.dto.response.ProfileCompletionResponse;
import platform.dto.response.ProfileResponse;
import platform.security.CustomUserDetails;
import platform.services.CandidateProfileService;
import platform.services.ProfileCompletionService;

@RestController
@RequestMapping("/api/candidate/profile")
@RequiredArgsConstructor
public class CandidateProfileController {

    private final CandidateProfileService profileService;
    private final ProfileCompletionService completionService;

    @GetMapping
    public ProfileResponse getMyProfile(@AuthenticationPrincipal CustomUserDetails principal) {
        return profileService.getMyProfile(principal.getId());
    }

    @PutMapping
    public ProfileResponse updateMyProfile(@AuthenticationPrincipal CustomUserDetails principal,
                                           @Valid @RequestBody UpdateProfileRequest request) {
        return profileService.updateMyProfile(principal.getId(), request);
    }

    @GetMapping("/completion")
    public ProfileCompletionResponse getCompletion(@AuthenticationPrincipal CustomUserDetails principal) {
        return completionService.compute(principal.getId());
    }

    @PutMapping("/visibility")
    public ProfileResponse updateVisibility(@AuthenticationPrincipal CustomUserDetails principal,
                                            @Valid @RequestBody UpdateVisibilityRequest request) {
        return profileService.updateVisibility(principal.getId(), request.visibility());
    }
}