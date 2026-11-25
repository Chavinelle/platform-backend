package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import platform.enums.ContractType;
import platform.enums.ProfileVisibility;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity @Table(name = "candidate_profiles")
@Getter @Setter @NoArgsConstructor
public class CandidateProfile {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", unique = true)
    private User user;

    @Column(nullable = false) private String firstName;
    @Column(nullable = false) private String lastName;
    private String phone;
    private String city;
    private String country;
    @Column(columnDefinition = "TEXT") private String summary;
    private String photoPath;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProfileVisibility visibility = ProfileVisibility.PRIVE;

    private String headline;
    private LocalDate birthDate;
    private String linkedinUrl;
    private String githubUrl;
    private String portfolioUrl;

    @Enumerated(EnumType.STRING)
    private ContractType desiredContractType;

    private String desiredLocation;
    private boolean mobile = false;
    private BigDecimal expectedSalary;

    private LocalDateTime createdAt = LocalDateTime.now();
}
