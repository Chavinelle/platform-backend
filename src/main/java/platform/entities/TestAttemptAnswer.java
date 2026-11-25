package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import platform.enums.TestQuestionType;

import java.math.BigDecimal;

/** Réponse à une question ; énoncé, type et points sont copiés au moment du passage. */
@Entity @Table(name = "test_attempt_answers")
@Getter @Setter @NoArgsConstructor
public class TestAttemptAnswer {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "attempt_id")
    private TestAttempt attempt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id")
    private TestQuestion question;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TestQuestionType questionType;

    @Column(nullable = false, columnDefinition = "TEXT") private String statement;
    @Column(nullable = false) private int points;
    @Column(nullable = false) private int sortOrder;

    @Column(columnDefinition = "TEXT") private String answerText;
    @Column(columnDefinition = "TEXT") private String selectedOptionIds;   // JSON
    private Boolean autoCorrect;
    private BigDecimal pointsAwarded;
    @Column(columnDefinition = "TEXT") private String graderComment;     // interne (RG7)
}
