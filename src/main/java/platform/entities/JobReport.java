package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import platform.enums.JobReportReason;
import platform.enums.JobReportStatus;

import java.time.LocalDateTime;

/** Signalement d'une offre par un visiteur ou un utilisateur. */
@Entity @Table(name = "job_reports")
@Getter @Setter @NoArgsConstructor
public class JobReport {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "job_id")
    private Job job;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private JobReportReason reason;

    @Column(columnDefinition = "TEXT") private String comment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reporter_id")
    private User reporter;

    private String reporterIpHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private JobReportStatus status = JobReportStatus.OUVERT;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "handled_by")
    private User handledBy;

    private LocalDateTime handledAt;
    private LocalDateTime createdAt = LocalDateTime.now();
}
