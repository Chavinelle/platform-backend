package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.NoteRequest;
import platform.dto.response.NoteResponse;
import platform.dto.response.PersonRef;
import platform.security.Actor;
import platform.security.CustomUserDetails;
import platform.services.ApplicationNoteService;

import java.util.List;

@RestController
@RequestMapping("/api/company/applications/{applicationId}/notes")
@RequiredArgsConstructor
public class ApplicationNoteController {

    private final ApplicationNoteService service;

    @GetMapping
    public List<NoteResponse> list(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId) {
        return service.list(Actor.of(u), applicationId);
    }

    /** Collègues que l'on peut mentionner dans une note (@Prénom Nom). */
    @GetMapping("/mentionable")
    public List<PersonRef> mentionable(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId) {
        return service.mentionable(Actor.of(u), applicationId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public NoteResponse create(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId,
                               @Valid @RequestBody NoteRequest request) {
        return service.create(Actor.of(u), applicationId, request.content(), request.mentionIds());
    }

    @PutMapping("/{noteId}")
    public NoteResponse update(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId,
                               @PathVariable Long noteId, @Valid @RequestBody NoteRequest request) {
        return service.update(Actor.of(u), applicationId, noteId, request.content(), request.mentionIds());
    }

    @DeleteMapping("/{noteId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long applicationId,
                       @PathVariable Long noteId) {
        service.delete(Actor.of(u), applicationId, noteId);
    }
}
