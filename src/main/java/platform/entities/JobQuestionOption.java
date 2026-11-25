package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity @Table(name = "job_question_options")
@Getter @Setter @NoArgsConstructor
public class JobQuestionOption {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id")
    private JobQuestion question;

    private int sortOrder;

    @Column(nullable = false)
    private String label;

    private boolean accepted = true;
}
