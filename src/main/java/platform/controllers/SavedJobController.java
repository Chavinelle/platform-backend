package platform.controllers;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.response.SavedJobItem;
import platform.security.CustomUserDetails;
import platform.services.SavedJobService;

import java.util.List;

@RestController
@RequestMapping("/api/candidate")
@RequiredArgsConstructor
public class SavedJobController {

    private final SavedJobService service;

    @GetMapping("/saved-jobs")
    public List<SavedJobItem> list(@AuthenticationPrincipal CustomUserDetails u) {
        return service.list(u.getId());
    }

    @GetMapping("/saved-jobs/ids")
    public List<Long> savedIds(@AuthenticationPrincipal CustomUserDetails u) {
        return service.savedIds(u.getId());
    }

    @PutMapping("/saved-jobs/{jobId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void save(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long jobId) {
        service.save(u.getId(), jobId);
    }

    @DeleteMapping("/saved-jobs/{jobId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long jobId) {
        service.remove(u.getId(), jobId);
    }

    /** Les offres auxquelles le candidat a déjà postulé (pour afficher « Déjà postulé » dans les listes). */
    @GetMapping("/applied-jobs/ids")
    public List<Long> appliedIds(@AuthenticationPrincipal CustomUserDetails u) {
        return service.appliedIds(u.getId());
    }
}