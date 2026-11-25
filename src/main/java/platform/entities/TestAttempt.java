package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import platform.enums.TestAttemptStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Passage d'un test par un candidat, via un lien unique. */
@Entity @Table(name = "test_attempts")
@Getter @Setter @NoArgsConstructor
public class TestAttempt {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    private Long version;                        // null tant que non enregistrée : Spring Data fait alors un persist (et non un merge)

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "test_id")
    private OnlineTest test;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "application_id")
    private Application application;

    /** Empreinte SHA-256 du jeton du lien : le jeton lui-même n'est jamais stocké. */
    @Column(nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TestAttemptStatus status = TestAttemptStatus.ENVOYE;

    @Column(nullable = false) private LocalDateTime deadline;
    @Column(nullable = false) private int durationMinutes;
    private LocalDateTime startedAt;
    private LocalDateTime mustFinishBy;
    private LocalDateTime submittedAt;

    private BigDecimal autoScore;
    private BigDecimal manualScore;
    private BigDecimal maxScore;
    private BigDecimal scorePercent;

    @OneToMany(mappedBy = "attempt", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC")
    private List<TestAttemptAnswer> answers = new ArrayList<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sent_by")
    private User sentBy;

    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();

    @PreUpdate
    void touch() {
        this.updatedAt = LocalDateTime.now();
    }
}
