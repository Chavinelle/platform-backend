package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.ChangeRoleRequest;
import platform.dto.request.InviteMemberRequest;
import platform.dto.response.InvitationResponse;
import platform.dto.response.MemberResponse;
import platform.exception.ResourceNotFoundException;
import platform.security.CustomUserDetails;
import platform.services.InvitationService;
import platform.services.TeamService;

import java.util.List;

@RestController
@RequestMapping("/api/company")
@RequiredArgsConstructor
public class CompanyTeamController {

    private static final String ADMIN = "hasRole('ADMIN_ENTREPRISE')";

    private final InvitationService invitationService;
    private final TeamService teamService;

    // ---------- Invitations ----------
    @PostMapping("/invitations")
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.CREATED)
    public InvitationResponse invite(@AuthenticationPrincipal CustomUserDetails u,
                                     @Valid @RequestBody InviteMemberRequest request) {
        return invitationService.create(companyId(u), u.getId(), request);
    }

    @GetMapping("/invitations")
    @PreAuthorize(ADMIN)
    public List<InvitationResponse> listInvitations(@AuthenticationPrincipal CustomUserDetails u) {
        return invitationService.list(companyId(u));
    }

    @DeleteMapping("/invitations/{id}")
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelInvitation(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        invitationService.cancel(companyId(u), id);
    }

    @PostMapping("/invitations/{id}/resend")
    @PreAuthorize(ADMIN)
    public InvitationResponse resendInvitation(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return invitationService.resend(companyId(u), id);
    }

    // ---------- Membres ----------
    @GetMapping("/members")
    public List<MemberResponse> listMembers(@AuthenticationPrincipal CustomUserDetails u) {
        return teamService.list(companyId(u), u.getId());
    }

    @PutMapping("/members/{userId}/role")
    @PreAuthorize(ADMIN)
    public MemberResponse changeRole(@AuthenticationPrincipal CustomUserDetails u,
                                     @PathVariable Long userId,
                                     @Valid @RequestBody ChangeRoleRequest request) {
        return teamService.changeRole(companyId(u), u.getId(), userId, request.role());
    }

    @DeleteMapping("/members/{userId}")
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long userId) {
        teamService.deactivate(companyId(u), u.getId(), userId);
    }

    private static Long companyId(CustomUserDetails u) {
        Long id = u.getCompanyId();
        if (id == null) {
            throw new ResourceNotFoundException("Aucune entreprise n'est associée à ce compte");
        }
        return id;
    }
}