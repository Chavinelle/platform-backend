package platform.controllers;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import platform.security.CustomUserDetails;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class UserController {

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me(@AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(Map.of(
                "id", principal.getId(),
                "email", principal.getUsername(),
                "role", principal.getAuthorities().iterator().next().getAuthority()));
    }

    // Endpoint de test réservé aux recruteurs (à supprimer ensuite)
    //@GetMapping("/test/recruteur")
    //@PreAuthorize("hasAnyRole('RECRUTEUR','ADMIN_ENTREPRISE')")
    //public ResponseEntity<String> recruteurOnly() {
    //  return ResponseEntity.ok("Accès recruteur OK");
    //}
}