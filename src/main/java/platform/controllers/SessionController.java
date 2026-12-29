package platform.controllers;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import platform.dto.response.LoginResponse;
import platform.security.CustomUserDetails;
import platform.services.AuthService;

/**
 * Session glissante : l'application renouvelle le jeton d'un utilisateur actif avant son expiration.
 * Route authentifiée (jeton encore valide exigé) ; hors de /api/auth, donc hors limite de débit de la connexion.
 */
@RestController
@RequestMapping("/api/session")
@RequiredArgsConstructor
public class SessionController {

    private final AuthService authService;

    /** Session glissante : nouveau jeton et rôle actuel du compte, demandés par l'application tant que l'utilisateur est actif. */
    @PostMapping("/refresh")
    public LoginResponse refresh(@AuthenticationPrincipal CustomUserDetails principal) {
        return authService.refresh(principal.getId());
    }
}
