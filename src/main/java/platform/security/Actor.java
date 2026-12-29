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

    /** L'administrateur de l'entreprise supervise tous les recrutements. */
    public boolean isCompanyAdmin() {
        return "ADMIN_ENTREPRISE".equals(role);
    }

    /**
     * Recruteur ou manager : n'intervient que sur les offres dont il fait partie de l'équipe
     * (créateur, responsable du recrutement ou évaluateur).
     */
    public boolean limitedToOwnJobs() {
        return !isCompanyAdmin();
    }
}