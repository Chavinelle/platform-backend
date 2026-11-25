package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import platform.enums.ContractType;
import platform.enums.ExperienceLevel;
import platform.enums.RemotePolicy;
import platform.enums.AlertFrequency;

import java.time.LocalDateTime;

@Entity @Table(name = "job_alerts")
@Getter @Setter @NoArgsConstructor
public class JobAlert {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "candidate_id")
    private CandidateProfile candidate;

    private String keywords;
    private String city;
    private String country;

    @Enumerated(EnumType.STRING) private ContractType contractType;
    @Enumerated(EnumType.STRING) private ExperienceLevel experienceLevel;
    @Enumerated(EnumType.STRING) private RemotePolicy remotePolicy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AlertFrequency frequency = AlertFrequency.QUOTIDIENNE;

    private boolean active = true;
    private LocalDateTime lastSentAt;
    private LocalDateTime createdAt = LocalDateTime.now();
}