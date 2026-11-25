package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;
import platform.enums.InterviewResponse;
import platform.enums.InterviewStatus;
import platform.enums.InterviewType;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

/** Entretien planifié pour une candidature. */
@Entity @Table(name = "interviews")
@Getter @Setter @NoArgsConstructor
public class Interview {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Verrou optimiste : incrémenté par Hibernate à chaque modification. */
    @Version
    private Long version;                        // null tant que non enregistrée : Spring Data fait alors un persist (et non un merge)

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "application_id")
    private Application application;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InterviewType interviewType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InterviewStatus status = InterviewStatus.PROPOSE;

    @Column(nullable = false) private LocalDateTime startsAt;
    @Column(nullable = false) private int durationMinutes;
    @Column(nullable = false) private LocalDateTime endsAt;      // toujours startsAt + durée, voir schedule()

    private String location;
    private String meetingUrl;

    @Column(columnDefinition = "TEXT")
    private String candidateMessage;                             // consignes envoyées au candidat

    /** Membres de l'entreprise qui mènent l'entretien. */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "interview_participants",
            joinColumns = @JoinColumn(name = "interview_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id"))
    @BatchSize(size = 50)
    private Set<User> participants = new LinkedHashSet<>();

    // ---- réponse du candidat ----
    @Enumerated(EnumType.STRING)
    private InterviewResponse candidateResponse;
    @Column(columnDefinition = "TEXT") private String candidateComment;
    private LocalDateTime candidateProposedAt;
    private LocalDateTime respondedAt;

    @Column(columnDefinition = "TEXT")
    private String cancelReason;                                 // interne (RG7)

    // ---- rappels automatiques ----
    @Column(name = "reminder_24h_sent_at") private LocalDateTime reminder24hSentAt;
    @Column(name = "reminder_1h_sent_at") private LocalDateTime reminder1hSentAt;

    /** Version de l'événement .ics (SEQUENCE) : +1 à chaque report ou annulation. */
    private int icsSequence = 0;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();

    /** Fixe le créneau ; la fin est recalculée pour que la détection de conflits reste juste. */
    public void schedule(LocalDateTime startsAt, int durationMinutes) {
        this.startsAt = startsAt;
        this.durationMinutes = durationMinutes;
        this.endsAt = startsAt.plusMinutes(durationMinutes);
    }

    /**
     * À la planification ou au report : un rappel dont l'échéance est déjà passée est marqué comme inutile
     * (l'invitation qui vient de partir en tient lieu). Sinon il est remis à zéro pour le nouveau créneau.
     */
    public void resetReminders(LocalDateTime now) {
        this.reminder24hSentAt = startsAt.minusHours(24).isAfter(now) ? null : now;
        this.reminder1hSentAt = startsAt.minusHours(1).isAfter(now) ? null : now;
    }

    @PreUpdate
    void touch() {
        this.updatedAt = LocalDateTime.now();
    }
}
