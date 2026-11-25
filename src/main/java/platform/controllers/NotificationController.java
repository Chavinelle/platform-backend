package platform.controllers;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.response.NotificationView;
import platform.dto.response.PageResponse;
import platform.security.CustomUserDetails;
import platform.services.NotificationInboxService;
import platform.services.NotificationPreferenceService;
import platform.dto.request.NotificationPreferencesRequest;
import platform.dto.response.NotificationPreferenceView;
import jakarta.validation.Valid;
import java.util.List;

import java.util.Map;

/** Notifications de l'utilisateur connecté, quel que soit son rôle (candidat ou entreprise). */
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationInboxService service;
    private final NotificationPreferenceService preferences;

    @GetMapping
    public PageResponse<NotificationView> list(@AuthenticationPrincipal CustomUserDetails u,
                                               @RequestParam(defaultValue = "false") boolean unreadOnly,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        return service.list(u.getId(), unreadOnly, page, size);
    }

    /** Compteur de la cloche, interrogé régulièrement : réponse minimale. */
    @GetMapping("/unread-count")
    public Map<String, Long> unreadCount(@AuthenticationPrincipal CustomUserDetails u) {
        return Map.of("count", service.unreadCount(u.getId()));
    }

    @PostMapping("/{id}/read")
    public NotificationView markRead(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return service.markRead(u.getId(), id);
    }

    @GetMapping("/preferences")
    public List<NotificationPreferenceView> getPreferences(@AuthenticationPrincipal CustomUserDetails u) {
        return preferences.get(u.getId());
    }

    @PutMapping("/preferences")
    public List<NotificationPreferenceView> updatePreferences(@AuthenticationPrincipal CustomUserDetails u,
                                                              @Valid @RequestBody NotificationPreferencesRequest request) {
        return preferences.update(u.getId(), request);
    }

    @PostMapping("/read-all")
    public Map<String, Integer> markAllRead(@AuthenticationPrincipal CustomUserDetails u) {
        return Map.of("updated", service.markAllRead(u.getId()));
    }
}
