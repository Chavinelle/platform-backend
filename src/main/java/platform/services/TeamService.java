package platform.services;

import platform.enums.AuditAction;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.response.MemberResponse;
import platform.entities.User;
import platform.enums.CompanyRole;
import platform.enums.UserStatus;
import platform.exception.BusinessException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.RoleRepository;
import platform.repositories.UserRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
public class TeamService {

    private final UserRepository userRepository;
    private final AuditService audit;
    private final RoleRepository roleRepository;

    @Transactional(readOnly = true)
    public List<MemberResponse> list(Long companyId, Long currentUserId) {
        return userRepository.findByCompanyIdOrderByCreatedAtAsc(companyId).stream()
                .map(u -> toResponse(u, currentUserId)).toList();
    }

    @Transactional
    public MemberResponse changeRole(Long companyId, Long actingUserId, Long targetId, CompanyRole role) {
        // celui qui agit est administrateur et ne peut pas se cibler lui-même :
        // l'entreprise garde donc toujours au moins un administrateur
        if (actingUserId.equals(targetId)) {
            throw new BusinessException("Vous ne pouvez pas modifier votre propre rôle");
        }
        User target = findMember(companyId, targetId);
        audit.record(AuditAction.ROLE_EQUIPE, "USER", target.getId(), companyId, target.getRole().getName() + " → " + role.name());
        target.setRole(roleRepository.findByName(role.name())
                .orElseThrow(() -> new IllegalStateException("Rôle introuvable : " + role)));
        return toResponse(target, actingUserId);
    }

    @Transactional
    public void deactivate(Long companyId, Long actingUserId, Long targetId) {
        if (actingUserId.equals(targetId)) {
            throw new BusinessException("Vous ne pouvez pas vous retirer vous-même de l'équipe");
        }
        findMember(companyId, targetId).setStatus(UserStatus.DESACTIVE);
        audit.record(AuditAction.MEMBRE_DESACTIVE, "USER", targetId, companyId, null);
    }

    private User findMember(Long companyId, Long userId) {
        return userRepository.findByIdAndCompanyId(userId, companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Membre introuvable"));
    }

    private static MemberResponse toResponse(User u, Long currentUserId) {
        return new MemberResponse(u.getId(), u.getFirstName(), u.getLastName(), u.getEmail(),
                u.getRole().getName(), u.getStatus(), u.isEmailVerified(), u.getCreatedAt(),
                u.getId().equals(currentUserId));
    }
}