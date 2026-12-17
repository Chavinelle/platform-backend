package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import platform.enums.UserStatus;

import java.time.LocalDateTime;

@Entity @Table(name = "users")
@Getter @Setter @NoArgsConstructor
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String firstName;

    @Column(nullable = false)
    private String lastName;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "role_id")
    private Role role;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id")
    private Company company;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserStatus status = UserStatus.ACTIF;

    private boolean emailVerified = false;
    private int failedLoginAttempts = 0;
    private LocalDateTime lockedUntil;
    /** Dernier changement de mot de passe : les jetons émis avant sont refusés (sessions fermées). */
    private LocalDateTime passwordChangedAt;
    /** Acceptation des conditions d'utilisation et de la politique de confidentialité (inscription). */
    private LocalDateTime termsAcceptedAt;
    private LocalDateTime erasedAt;          // droit à l'effacement (11.8) : données personnelles supprimées
    private LocalDateTime createdAt = LocalDateTime.now();
}
