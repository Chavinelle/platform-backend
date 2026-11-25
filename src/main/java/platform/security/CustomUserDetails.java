package platform.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import platform.entities.User;
import platform.enums.UserStatus;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public class CustomUserDetails implements UserDetails {

    private final User user;
    /** Entreprise suspendue ou refusée : ses membres n'ont plus accès (calculé au chargement, hors session). */
    private final boolean companyBlocked;

    public CustomUserDetails(User user) {
        this.user = user;
        this.companyBlocked = user.getCompany() != null && org.hibernate.Hibernate.isInitialized(user.getCompany())
                && (user.getCompany().getStatus() == platform.enums.CompanyStatus.SUSPENDUE
                    || user.getCompany().getStatus() == platform.enums.CompanyStatus.REFUSEE);
    }

    public User getUser() { return user; }
    public Long getId() { return user.getId(); }
    public Long getCompanyId() { return user.getCompany() != null ? user.getCompany().getId() : null; }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().getName()));
    }

    @Override public String getPassword() { return user.getPasswordHash(); }
    @Override public String getUsername() { return user.getEmail(); }
    @Override public boolean isAccountNonExpired() { return true; }
    @Override public boolean isCredentialsNonExpired() { return true; }

    @Override
    public boolean isAccountNonLocked() {
        return user.getLockedUntil() == null || user.getLockedUntil().isBefore(LocalDateTime.now());
    }

    @Override
    public boolean isEnabled() { return user.getStatus() == UserStatus.ACTIF && !companyBlocked; }

    public String getRoleName() {
        return user.getRole().getName();
    }
}