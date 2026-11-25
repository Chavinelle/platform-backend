package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.OnlineTestRequest;
import platform.dto.response.OnlineTestResponse;
import platform.security.Actor;
import platform.security.CustomUserDetails;
import platform.services.OnlineTestService;

import java.util.List;

/** Tests en ligne de l'entreprise (lecture : tous les membres ; écriture : administrateur et recruteurs). */
@RestController
@RequestMapping("/api/company/tests")
@RequiredArgsConstructor
public class OnlineTestController {

    private final OnlineTestService service;

    @GetMapping
    public List<OnlineTestResponse> list(@AuthenticationPrincipal CustomUserDetails u,
                                         @RequestParam(defaultValue = "false") boolean includeArchived) {
        return service.list(Actor.of(u), includeArchived);
    }

    @GetMapping("/{id}")
    public OnlineTestResponse get(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return service.get(Actor.of(u), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OnlineTestResponse create(@AuthenticationPrincipal CustomUserDetails u,
                                     @Valid @RequestBody OnlineTestRequest request) {
        return service.create(Actor.of(u), request);
    }

    /** Refusé si le test a déjà été envoyé à un candidat (le dupliquer). */
    @PutMapping("/{id}")
    public OnlineTestResponse update(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id,
                                     @Valid @RequestBody OnlineTestRequest request) {
        return service.update(Actor.of(u), id, request);
    }

    @PostMapping("/{id}/duplicate")
    @ResponseStatus(HttpStatus.CREATED)
    public OnlineTestResponse duplicate(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return service.duplicate(Actor.of(u), id);
    }

    @PostMapping("/{id}/restore")
    public OnlineTestResponse restore(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return service.restore(Actor.of(u), id);
    }

    /** Supprime un test jamais envoyé, archive les autres. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        service.remove(Actor.of(u), id);
    }
}
