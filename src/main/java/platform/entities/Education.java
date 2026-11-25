package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Entity @Table(name = "educations")
@Getter @Setter @NoArgsConstructor
public class Education {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "profile_id")
    private CandidateProfile profile;

    @Column(nullable = false) private String degree;
    @Column(nullable = false) private String institution;
    private String fieldOfStudy;
    private LocalDate startDate;
    private LocalDate endDate;
    @Column(columnDefinition = "TEXT") private String description;
}