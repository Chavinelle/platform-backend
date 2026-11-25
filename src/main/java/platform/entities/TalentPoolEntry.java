package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

/** Candidat dans le vivier d'une entreprise (10.6). */
@Entity @Table(name = "talent_pool_entries")
@Getter @Setter @NoArgsConstructor
public class TalentPoolEntry {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id")
    private Company company;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "candidate_id")
    private CandidateProfile candidate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_application_id")
    private Application sourceApplication;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "added_by")
    private User addedBy;

    @Column(columnDefinition = "TEXT") private String note;          // interne (RG7)

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "talent_pool_entry_tags", joinColumns = @JoinColumn(name = "entry_id"))
    @Column(name = "tag")
    private Set<String> tags = new LinkedHashSet<>();

    @ManyToMany(mappedBy = "members", fetch = FetchType.LAZY)
    private Set<TalentList> lists = new LinkedHashSet<>();

    private LocalDateTime addedAt = LocalDateTime.now();
    private LocalDateTime lastActivityAt = LocalDateTime.now();
    @Column(nullable = false) private LocalDateTime expiresAt;
}
