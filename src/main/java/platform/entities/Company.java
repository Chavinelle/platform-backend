package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import platform.enums.CompanyStatus;

import java.time.LocalDateTime;

@Entity @Table(name = "companies")
@Getter @Setter @NoArgsConstructor
public class Company {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false) private String name;
    private String sector;
    private String size;
    private String country;
    private String website;
    private String logoPath;
    @Column(columnDefinition = "TEXT") private String description;
    private String bannerPath;
    @Column(columnDefinition = "TEXT") private String coreValues;
    private String city;
    private String linkedinUrl;
    private String facebookUrl;
    private String xUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CompanyStatus status = CompanyStatus.EN_ATTENTE;

    /** Motif du dernier refus ou de la dernière suspension (communiqué à l'entreprise). */
    @Column(columnDefinition = "TEXT") private String statusReason;
    private LocalDateTime statusChangedAt;

    private LocalDateTime createdAt = LocalDateTime.now();
}
