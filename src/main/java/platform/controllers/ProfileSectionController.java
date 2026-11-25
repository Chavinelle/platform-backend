package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.EducationRequest;
import platform.dto.request.ExperienceRequest;
import platform.dto.request.LanguageRequest;
import platform.dto.request.SkillRequest;
import platform.dto.response.EducationResponse;
import platform.dto.response.ExperienceResponse;
import platform.dto.response.LanguageResponse;
import platform.dto.response.SkillResponse;
import platform.security.CustomUserDetails;
import platform.services.ProfileSectionService;

import java.util.List;

@RestController
@RequestMapping("/api/candidate")
@RequiredArgsConstructor
public class ProfileSectionController {

    private final ProfileSectionService service;

    // ---------- Expériences ----------
    @GetMapping("/experiences")
    public List<ExperienceResponse> listExperiences(@AuthenticationPrincipal CustomUserDetails u) {
        return service.listExperiences(u.getId());
    }

    @PostMapping("/experiences") @ResponseStatus(HttpStatus.CREATED)
    public ExperienceResponse createExperience(@AuthenticationPrincipal CustomUserDetails u,
                                               @Valid @RequestBody ExperienceRequest req) {
        return service.createExperience(u.getId(), req);
    }

    @PutMapping("/experiences/{id}")
    public ExperienceResponse updateExperience(@AuthenticationPrincipal CustomUserDetails u,
                                               @PathVariable Long id,
                                               @Valid @RequestBody ExperienceRequest req) {
        return service.updateExperience(u.getId(), id, req);
    }

    @DeleteMapping("/experiences/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteExperience(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        service.deleteExperience(u.getId(), id);
    }

    // ---------- Formations ----------
    @GetMapping("/educations")
    public List<EducationResponse> listEducations(@AuthenticationPrincipal CustomUserDetails u) {
        return service.listEducations(u.getId());
    }

    @PostMapping("/educations") @ResponseStatus(HttpStatus.CREATED)
    public EducationResponse createEducation(@AuthenticationPrincipal CustomUserDetails u,
                                             @Valid @RequestBody EducationRequest req) {
        return service.createEducation(u.getId(), req);
    }

    @PutMapping("/educations/{id}")
    public EducationResponse updateEducation(@AuthenticationPrincipal CustomUserDetails u,
                                             @PathVariable Long id,
                                             @Valid @RequestBody EducationRequest req) {
        return service.updateEducation(u.getId(), id, req);
    }

    @DeleteMapping("/educations/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteEducation(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        service.deleteEducation(u.getId(), id);
    }

    // ---------- Compétences ----------
    @GetMapping("/skills")
    public List<SkillResponse> listSkills(@AuthenticationPrincipal CustomUserDetails u) {
        return service.listSkills(u.getId());
    }

    @PostMapping("/skills") @ResponseStatus(HttpStatus.CREATED)
    public SkillResponse createSkill(@AuthenticationPrincipal CustomUserDetails u,
                                     @Valid @RequestBody SkillRequest req) {
        return service.createSkill(u.getId(), req);
    }

    @PutMapping("/skills/{id}")
    public SkillResponse updateSkill(@AuthenticationPrincipal CustomUserDetails u,
                                     @PathVariable Long id, @Valid @RequestBody SkillRequest req) {
        return service.updateSkill(u.getId(), id, req);
    }

    @DeleteMapping("/skills/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSkill(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        service.deleteSkill(u.getId(), id);
    }

    // ---------- Langues ----------
    @GetMapping("/languages")
    public List<LanguageResponse> listLanguages(@AuthenticationPrincipal CustomUserDetails u) {
        return service.listLanguages(u.getId());
    }

    @PostMapping("/languages") @ResponseStatus(HttpStatus.CREATED)
    public LanguageResponse createLanguage(@AuthenticationPrincipal CustomUserDetails u,
                                           @Valid @RequestBody LanguageRequest req) {
        return service.createLanguage(u.getId(), req);
    }

    @PutMapping("/languages/{id}")
    public LanguageResponse updateLanguage(@AuthenticationPrincipal CustomUserDetails u,
                                           @PathVariable Long id, @Valid @RequestBody LanguageRequest req) {
        return service.updateLanguage(u.getId(), id, req);
    }

    @DeleteMapping("/languages/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteLanguage(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        service.deleteLanguage(u.getId(), id);
    }
}