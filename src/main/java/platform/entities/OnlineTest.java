package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Test en ligne (table « tests ») : sélection ordonnée de questions de la banque. */
@Entity @Table(name = "tests")
@Getter @Setter @NoArgsConstructor
public class OnlineTest {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id")
    private Company company;

    @Column(nullable = false) private String title;
    @Column(columnDefinition = "TEXT") private String instructions;
    @Column(nullable = false) private int durationMinutes;
    private boolean archived = false;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "test_items",
            joinColumns = @JoinColumn(name = "test_id"),
            inverseJoinColumns = @JoinColumn(name = "question_id"))
    @OrderColumn(name = "sort_order")
    private List<TestQuestion> questions = new ArrayList<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();

    @PreUpdate
    void touch() {
        this.updatedAt = LocalDateTime.now();
    }
}
