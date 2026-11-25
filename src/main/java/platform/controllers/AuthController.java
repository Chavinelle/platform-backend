package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import platform.dto.request.*;
import platform.dto.response.LoginResponse;
import platform.dto.response.MessageResponse;
import platform.dto.response.RegisterResponse;
import platform.services.AuthService;
import platform.services.VerificationService;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final VerificationService verificationService;

    @PostMapping("/register/candidate")
    public ResponseEntity<RegisterResponse> registerCandidate(
            @Valid @RequestBody RegisterCandidateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.registerCandidate(request));
    }

    @PostMapping("/register/company")
    public ResponseEntity<RegisterResponse> registerCompany(
            @Valid @RequestBody RegisterCompanyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.registerCompany(request));
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        // JWT sans état : la déconnexion consiste à supprimer le jeton côté Angular.
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/verify-email")
    public ResponseEntity<MessageResponse> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        verificationService.verifyEmail(request.email(), request.code());
        return ResponseEntity.ok(new MessageResponse("Adresse e-mail vérifiée. Vous pouvez vous connecter."));
    }

    @PostMapping("/resend-verification")
    public ResponseEntity<MessageResponse> resend(@Valid @RequestBody ResendCodeRequest request) {
        verificationService.resendEmailVerification(request.email());
        return ResponseEntity.ok(new MessageResponse(
                "Si ce compte existe et n'est pas encore vérifié, un nouveau code a été envoyé."));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<MessageResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        verificationService.sendPasswordResetCode(request.email());
        return ResponseEntity.ok(new MessageResponse(
                "Si ce compte existe, un code de réinitialisation a été envoyé."));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<MessageResponse> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        verificationService.resetPassword(request.email(), request.code(), request.newPassword());
        return ResponseEntity.ok(new MessageResponse(
                "Mot de passe modifié. Vous pouvez vous connecter."));
    }
}