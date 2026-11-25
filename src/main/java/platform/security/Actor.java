package platform.security;

import platform.exception.ResourceNotFoundException;

public record Actor(Long userId, Long companyId, String role) {

    public static Actor of(CustomUserDetails u) {
        Long companyId = u.getCompanyId();
        if (companyId == null) {
            throw new ResourceNotFoundException("Aucune entreprise n'est associée à ce compte");
        }
        return new Actor(u.getId(), companyId, u.getRoleName());
    }

    public boolean isManager() {
        return "MANAGER".equals(role);
    }
}