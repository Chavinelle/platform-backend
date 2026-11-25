package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Entity @Table(name = "experiences")
@Getter @Setter @NoArgsConstructor
public class Experience {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "profile_id")
    private CandidateProfile profile;

    @Column(nullable = false) private String jobTitle;
    @Column(nullable = false) private String companyName;
    private String location;
    @Column(nullable = false) private LocalDate startDate;
    private LocalDate endDate;
    private boolean currentJob = false;
    @Column(columnDefinition = "TEXT") private String description;
}
