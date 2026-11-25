package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import platform.enums.DocumentType;

import java.time.LocalDateTime;

@Entity @Table(name = "documents")
@Getter @Setter @NoArgsConstructor
public class Document {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "profile_id")
    private CandidateProfile profile;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DocumentType docType;

    @Column(nullable = false) private String originalName;
    @Column(nullable = false, unique = true) private String storedName;
    @Column(nullable = false) private String contentType;
    @Column(nullable = false) private long sizeBytes;
    private boolean defaultDocument = false;
    private LocalDateTime uploadedAt = LocalDateTime.now();
}