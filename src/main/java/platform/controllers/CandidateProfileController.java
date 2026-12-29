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
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import platform.dto.response.DocumentResponse;
import platform.services.CandidateCvService;
import platform.services.CandidateProfileService;
import platform.storage.FileResponses;
import platform.services.ProfileCompletionService;

@RestController
@RequestMapping("/api/candidate/profile")
@RequiredArgsConstructor
public class CandidateProfileController {

    private final CandidateProfileService profileService;
    private final ProfileCompletionService completionService;
    private final CandidateCvService cvService;

    /** CV généré depuis le profil, en PDF ({@code inline=true} : aperçu au lieu d'un téléchargement). */
    @GetMapping("/cv")
    public ResponseEntity<Resource> generatedCv(@AuthenticationPrincipal CustomUserDetails principal,
                                                @RequestParam(defaultValue = "false") boolean inline) {
        return FileResponses.of(cvService.download(principal.getId()), inline);
    }

    /** Ajoute le CV généré aux documents du candidat (pour postuler avec). */
    @PostMapping("/cv")
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentResponse saveGeneratedCv(@AuthenticationPrincipal CustomUserDetails principal) {
        return cvService.saveToDocuments(principal.getId());
    }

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