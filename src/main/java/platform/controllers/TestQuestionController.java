package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.TestQuestionRequest;
import platform.dto.response.TestQuestionResponse;
import platform.enums.TestQuestionType;
import platform.security.Actor;
import platform.security.CustomUserDetails;
import platform.services.TestQuestionService;

import java.util.List;

/** Banque de questions (lecture : tous les membres ; écriture : administrateur et recruteurs). */
@RestController
@RequestMapping("/api/company/test-questions")
@RequiredArgsConstructor
public class TestQuestionController {

    private final TestQuestionService service;

    @GetMapping
    public List<TestQuestionResponse> list(@AuthenticationPrincipal CustomUserDetails u,
                                           @RequestParam(defaultValue = "false") boolean includeArchived,
                                           @RequestParam(required = false) String category,
                                           @RequestParam(required = false) TestQuestionType type) {
        return service.list(Actor.of(u), includeArchived, category, type);
    }

    @GetMapping("/categories")
    public List<String> categories(@AuthenticationPrincipal CustomUserDetails u) {
        return service.categories(Actor.of(u));
    }

    @GetMapping("/{id}")
    public TestQuestionResponse get(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return service.get(Actor.of(u), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TestQuestionResponse create(@AuthenticationPrincipal CustomUserDetails u,
                                       @Valid @RequestBody TestQuestionRequest request) {
        return service.create(Actor.of(u), request);
    }

    /** Refusé si la question fait partie d'un test déjà envoyé (la dupliquer). */
    @PutMapping("/{id}")
    public TestQuestionResponse update(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id,
                                       @Valid @RequestBody TestQuestionRequest request) {
        return service.update(Actor.of(u), id, request);
    }

    @PostMapping("/{id}/duplicate")
    @ResponseStatus(HttpStatus.CREATED)
    public TestQuestionResponse duplicate(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return service.duplicate(Actor.of(u), id);
    }

    @PostMapping("/{id}/restore")
    public TestQuestionResponse restore(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return service.restore(Actor.of(u), id);
    }

    /** Supprime une question présente dans aucun test, archive les autres. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        service.remove(Actor.of(u), id);
    }
}
