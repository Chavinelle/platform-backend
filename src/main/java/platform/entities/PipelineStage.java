package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import platform.enums.StageKind;

@Entity @Table(name = "pipeline_stages")
@Getter @Setter @NoArgsConstructor
public class PipelineStage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id")
    private Company company;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_id")
    private Job job;                         // null = modèle de l'entreprise

    @Column(nullable = false)
    private String name;

    private int sortOrder;

    @Column(nullable = false, length = 7)
    private String color = "#64748b";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StageKind kind = StageKind.STANDARD;
}