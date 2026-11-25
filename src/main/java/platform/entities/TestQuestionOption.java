package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Choix d'un QCM ; {@code correct} n'est jamais envoyé au candidat. */
@Entity @Table(name = "test_question_options")
@Getter @Setter @NoArgsConstructor
public class TestQuestionOption {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id")
    private TestQuestion question;

    @Column(nullable = false) private String label;
    private boolean correct = false;
    @Column(nullable = false) private int sortOrder;
}
