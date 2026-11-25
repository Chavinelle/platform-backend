package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import platform.enums.QuestionType;

import java.util.ArrayList;
import java.util.List;

@Entity @Table(name = "job_questions")
@Getter @Setter @NoArgsConstructor
public class JobQuestion {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "job_id")
    private Job job;

    private int sortOrder;

    @Column(nullable = false, length = 500)
    private String label;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private QuestionType questionType;

    private boolean required = true;
    private boolean knockout = false;
    private String expectedAnswer;           // "OUI" ou "NON"

    @OneToMany(mappedBy = "question", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC")
    private List<JobQuestionOption> options = new ArrayList<>();
}
