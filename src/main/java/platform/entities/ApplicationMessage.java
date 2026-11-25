package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import platform.enums.MessageSide;

import java.time.LocalDateTime;

/** Message entre le candidat et l'entreprise, à propos d'une candidature (table « messages »). */
@Entity @Table(name = "messages")
@Getter @Setter @NoArgsConstructor
public class ApplicationMessage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "application_id")
    private Application application;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sender_id")
    private User sender;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MessageSide senderSide;

    @Column(nullable = false, columnDefinition = "TEXT") private String body;
    private LocalDateTime readAt;
    private LocalDateTime createdAt = LocalDateTime.now();
}
