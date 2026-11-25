package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Note d'un critère (1 à 5). Libellé et poids sont copiés depuis la grille au moment de l'évaluation. */
@Entity @Table(name = "evaluation_scores")
@Getter @Setter @NoArgsConstructor
public class EvaluationScore {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "evaluation_id")
    private Evaluation evaluation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "criterion_id")
    private EvaluationCriterion criterion;

    @Column(nullable = false) private String label;
    @Column(nullable = false) private int weight;
    private Short score;
    private String comment;
    @Column(nullable = false) private int sortOrder;
}
