package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import platform.enums.QuestionType;

@Entity @Table(name = "application_answers")
@Getter @Setter @NoArgsConstructor
public class ApplicationAnswer {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "application_id")
    private Application application;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id")
    private JobQuestion question;

    private int sortOrder;

    @Column(nullable = false, length = 500)
    private String questionLabel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private QuestionType questionType;

    @Column(columnDefinition = "TEXT")
    private String answerText;

    private boolean knockoutFailed = false;
}