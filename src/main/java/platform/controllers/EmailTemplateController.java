package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.EmailTemplateRequest;
import platform.dto.response.EmailPreview;
import platform.dto.response.EmailTemplateView;
import platform.enums.EmailTemplateType;
import platform.security.Actor;
import platform.security.CustomUserDetails;
import platform.services.EmailTemplateService;

import java.util.List;

/** Modèles d'e-mails de l'entreprise (lecture : administrateur et recruteurs ; écriture : administrateur). */
@RestController
@RequestMapping("/api/company/email-templates")
@RequiredArgsConstructor
public class EmailTemplateController {

    private final EmailTemplateService service;

    @GetMapping
    public List<EmailTemplateView> list(@AuthenticationPrincipal CustomUserDetails u) {
        return service.list(Actor.of(u));
    }

    @PutMapping("/{type}")
    public EmailTemplateView save(@AuthenticationPrincipal CustomUserDetails u, @PathVariable EmailTemplateType type,
                                  @Valid @RequestBody EmailTemplateRequest request) {
        return service.save(Actor.of(u), type, request);
    }

    /** Rétablit le texte par défaut. */
    @DeleteMapping("/{type}")
    public EmailTemplateView reset(@AuthenticationPrincipal CustomUserDetails u, @PathVariable EmailTemplateType type) {
        return service.reset(Actor.of(u), type);
    }

    /** Aperçu avec des valeurs d'exemple, sans enregistrer. */
    @PostMapping("/{type}/preview")
    public EmailPreview preview(@AuthenticationPrincipal CustomUserDetails u, @PathVariable EmailTemplateType type,
                                @Valid @RequestBody EmailTemplateRequest request) {
        return service.preview(Actor.of(u), type, request);
    }
}
