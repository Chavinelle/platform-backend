package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.EvaluationTemplateRequest;
import platform.dto.response.EvaluationTemplateResponse;
import platform.security.Actor;
import platform.security.CustomUserDetails;
import platform.services.EvaluationTemplateService;

import java.util.List;

/** Grilles d'évaluation de l'entreprise (lecture : tous les membres ; écriture : administrateur et recruteurs). */
@RestController
@RequestMapping("/api/company/evaluation-templates")
@RequiredArgsConstructor
public class EvaluationTemplateController {

    private final EvaluationTemplateService service;

    @GetMapping
    public List<EvaluationTemplateResponse> list(@AuthenticationPrincipal CustomUserDetails u,
                                                 @RequestParam(defaultValue = "false") boolean includeArchived) {
        return service.list(Actor.of(u), includeArchived);
    }

    @GetMapping("/{id}")
    public EvaluationTemplateResponse get(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return service.get(Actor.of(u), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EvaluationTemplateResponse create(@AuthenticationPrincipal CustomUserDetails u,
                                             @Valid @RequestBody EvaluationTemplateRequest request) {
        return service.create(Actor.of(u), request);
    }

    /** Si la grille est déjà utilisée et que ses critères changent, une nouvelle version est créée (newVersion=true). */
    @PutMapping("/{id}")
    public EvaluationTemplateResponse update(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id,
                                             @Valid @RequestBody EvaluationTemplateRequest request) {
        return service.update(Actor.of(u), id, request);
    }

    @PostMapping("/{id}/default")
    public EvaluationTemplateResponse makeDefault(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return service.makeDefault(Actor.of(u), id);
    }

    @PostMapping("/{id}/restore")
    public EvaluationTemplateResponse restore(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return service.restore(Actor.of(u), id);
    }

    /** Supprime une grille jamais utilisée, archive une grille utilisée. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        service.remove(Actor.of(u), id);
    }
}
