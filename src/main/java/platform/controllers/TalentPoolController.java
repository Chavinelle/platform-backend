package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.TalentPoolRequests;
import platform.dto.response.PageResponse;
import platform.dto.response.TalentPoolViews;
import platform.security.Actor;
import platform.security.CustomUserDetails;
import platform.services.TalentPoolService;

import java.util.List;
import java.util.Map;

/** Vivier de talents : côté entreprise (/api/company/talent-pool) et côté candidat (/api/candidate/talent-pools). */
@RestController
@RequiredArgsConstructor
public class TalentPoolController {

    private final TalentPoolService service;

    @GetMapping("/api/company/talent-pool")
    public PageResponse<TalentPoolViews.Item> search(@AuthenticationPrincipal CustomUserDetails u,
                                                     @RequestParam(required = false) String q,
                                                     @RequestParam(required = false) String skill,
                                                     @RequestParam(required = false) String city,
                                                     @RequestParam(required = false) String tag,
                                                     @RequestParam(required = false) Long listId,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return service.search(Actor.of(u), q, skill, city, tag, listId, page, size);
    }

    /** Ajout depuis une candidature ; renvoie {@code created=false} si le candidat y était déjà (note et étiquettes complétées). */
    @PostMapping("/api/company/talent-pool")
    public TalentPoolViews.Item add(@AuthenticationPrincipal CustomUserDetails u, @Valid @RequestBody TalentPoolRequests.Add req) {
        return service.add(Actor.of(u), req);
    }

    @GetMapping("/api/company/talent-pool/tags")
    public List<String> tags(@AuthenticationPrincipal CustomUserDetails u) {
        return service.tags(Actor.of(u));
    }

    @PutMapping("/api/company/talent-pool/{entryId}")
    public TalentPoolViews.Item update(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long entryId,
                                       @Valid @RequestBody TalentPoolRequests.Update req) {
        return service.update(Actor.of(u), entryId, req);
    }

    @DeleteMapping("/api/company/talent-pool/{entryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long entryId) {
        service.remove(Actor.of(u), entryId);
    }

    /** Rattache le candidat à une offre ; renvoie l'identifiant de la candidature créée. */
    @PostMapping("/api/company/talent-pool/{entryId}/propose")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> propose(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long entryId,
                                     @Valid @RequestBody TalentPoolRequests.Propose req) {
        return Map.of("applicationId", service.propose(Actor.of(u), entryId, req.jobId()));
    }

    // ---- listes ----
    @GetMapping("/api/company/talent-lists")
    public List<TalentPoolViews.TalentListView> lists(@AuthenticationPrincipal CustomUserDetails u) {
        return service.lists(Actor.of(u));
    }

    @PostMapping("/api/company/talent-lists")
    public List<TalentPoolViews.TalentListView> createList(@AuthenticationPrincipal CustomUserDetails u,
                                                           @Valid @RequestBody TalentPoolRequests.ListName req) {
        return service.createList(Actor.of(u), req.name());
    }

    @DeleteMapping("/api/company/talent-lists/{listId}")
    public List<TalentPoolViews.TalentListView> deleteList(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long listId) {
        return service.deleteList(Actor.of(u), listId);
    }

    @PutMapping("/api/company/talent-lists/{listId}/members/{entryId}")
    public TalentPoolViews.Item addMember(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long listId, @PathVariable Long entryId) {
        return service.setMembership(Actor.of(u), listId, entryId, true);
    }

    @DeleteMapping("/api/company/talent-lists/{listId}/members/{entryId}")
    public TalentPoolViews.Item removeMember(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long listId, @PathVariable Long entryId) {
        return service.setMembership(Actor.of(u), listId, entryId, false);
    }

    // ---- candidat ----
    @GetMapping("/api/candidate/talent-pools")
    public List<TalentPoolViews.CandidatePool> myPools(@AuthenticationPrincipal CustomUserDetails u) {
        return service.myPools(u.getId());
    }

    /** Le candidat se retire du vivier d'une entreprise. */
    @DeleteMapping("/api/candidate/talent-pools/{entryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long entryId) {
        service.leave(u.getId(), entryId);
    }
}
