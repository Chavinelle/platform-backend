package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;
import platform.enums.ApplicationStatus;
import platform.enums.ApplicationSource;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity @Table(name = "applications")
@Getter @Setter @NoArgsConstructor
public class Application {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "job_id")
    private Job job;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "candidate_id")
    private CandidateProfile candidate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "stage_id")
    private PipelineStage stage;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ApplicationStatus status = ApplicationStatus.RECUE;

    @Column(columnDefinition = "TEXT")
    private String coverLetter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ApplicationSource source = ApplicationSource.PLATEFORME;

    private BigDecimal score;

    private Short rating;                    // 1 à 5 étoiles, null = non notée

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "application_tags", joinColumns = @JoinColumn(name = "application_id"))
    @Column(name = "name")
    @BatchSize(size = 50)                    // une seule requête pour toute une page de la liste
    private Set<String> tags = new LinkedHashSet<>();
    private boolean knockoutFlagged = false;

    @Column(nullable = false)
    private LocalDateTime consentAt;

    private LocalDateTime appliedAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();
    private LocalDateTime withdrawnAt;

    @PreUpdate
    void touch() {
        this.updatedAt = LocalDateTime.now();
    }
}