package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Critère pondéré d'une grille (poids de 1 à 100). */
@Entity @Table(name = "evaluation_criteria")
@Getter @Setter @NoArgsConstructor
public class EvaluationCriterion {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "template_id")
    private EvaluationTemplate template;

    @Column(nullable = false) private String label;
    private String description;
    @Column(nullable = false) private int weight;
    @Column(nullable = false) private int sortOrder;
}
