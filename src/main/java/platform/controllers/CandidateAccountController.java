package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import platform.dto.request.EraseAccountRequest;
import platform.security.CustomUserDetails;
import platform.services.AccountErasureService;

/** Compte du candidat : droit à l'effacement (11.8). */
@RestController
@RequestMapping("/api/candidate/account")
@RequiredArgsConstructor
public class CandidateAccountController {

    private final AccountErasureService erasure;

    /** Définitif : le jeton de connexion est refusé dès la requête suivante (compte désactivé). */
    @PostMapping("/erase")
    public ResponseEntity<Void> erase(@AuthenticationPrincipal CustomUserDetails u, @Valid @RequestBody EraseAccountRequest request) {
        erasure.eraseOwnAccount(u.getId(), request.password(), request.confirmation());
        return ResponseEntity.noContent().build();
    }
}
