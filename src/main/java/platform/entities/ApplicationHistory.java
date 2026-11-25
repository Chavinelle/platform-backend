package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import platform.enums.ApplicationStatus;

import java.time.LocalDateTime;

@Entity @Table(name = "application_history")
@Getter @Setter @NoArgsConstructor
public class ApplicationHistory {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "application_id")
    private Application application;

    private String fromStageName;
    private String toStageName;

    @Enumerated(EnumType.STRING) private ApplicationStatus fromStatus;
    @Enumerated(EnumType.STRING) private ApplicationStatus toStatus;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "author_id")
    private User author;

    @Column(columnDefinition = "TEXT")
    private String reason;                       // interne : jamais exposé au candidat (RG7)

    @Column(columnDefinition = "TEXT")
    private String candidateMessage;             // message envoyé au candidat (ex. rejet, RG6)

    private LocalDateTime createdAt = LocalDateTime.now();
}