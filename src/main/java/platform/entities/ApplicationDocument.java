package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import platform.enums.ApplicationDocumentKind;

import java.time.LocalDateTime;

@Entity @Table(name = "application_documents")
@Getter @Setter @NoArgsConstructor
public class ApplicationDocument {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "application_id")
    private Application application;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ApplicationDocumentKind kind;

    @Column(nullable = false) private String originalName;
    @Column(nullable = false, unique = true) private String storedName;
    @Column(nullable = false) private String contentType;
    @Column(nullable = false) private long sizeBytes;
    private LocalDateTime createdAt = LocalDateTime.now();
}