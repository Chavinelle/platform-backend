package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.AcceptInvitationRequest;
import platform.dto.response.InvitationPreviewResponse;
import platform.dto.response.RegisterResponse;
import platform.services.InvitationService;

@RestController
@RequestMapping("/api/auth/invitations")
@RequiredArgsConstructor
public class InvitationPublicController {

    private final InvitationService invitationService;

    @GetMapping("/{token}")
    public InvitationPreviewResponse preview(@PathVariable String token) {
        return invitationService.preview(token);
    }

    @PostMapping("/accept")
    @ResponseStatus(HttpStatus.CREATED)
    public RegisterResponse accept(@Valid @RequestBody AcceptInvitationRequest request) {
        return invitationService.accept(request);
    }
}