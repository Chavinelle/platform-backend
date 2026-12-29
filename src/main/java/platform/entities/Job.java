package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import platform.enums.ContractType;
import platform.enums.ExperienceLevel;
import platform.enums.RemotePolicy;
import platform.enums.JobStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity @Table(name = "jobs")
@Getter @Setter @NoArgsConstructor
public class Job {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id")
    private Company company;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id")
    private Department department;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "manager_id")
    private User manager;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT") private String description;
    @Column(columnDefinition = "TEXT") private String missions;
    @Column(columnDefinition = "TEXT") private String requiredProfile;
    @Column(columnDefinition = "TEXT") private String benefits;

    @Enumerated(EnumType.STRING) private ContractType contractType;
    @Enumerated(EnumType.STRING) private ExperienceLevel experienceLevel;

    private String city;
    private String country;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RemotePolicy remotePolicy = RemotePolicy.SUR_SITE;

    private BigDecimal salaryMin;
    private BigDecimal salaryMax;
    private String salaryCurrency;

    private int positionsCount = 1;
    private LocalDate deadline;
    private LocalDateTime publishAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private JobStatus status = JobStatus.BROUILLON;

    private LocalDateTime publishedAt;
    private LocalDateTime closedAt;

    /** Retrait par la modération (10.3) : invisible au public, l'entreprise ne peut pas republier. */
    private LocalDateTime moderatedAt;
    @Column(columnDefinition = "TEXT") private String moderationReason;
    private int viewsCount = 0;

    @Column(name = "is_template")
    private boolean template = false;
    private String templateName;

    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "job_skills", joinColumns = @JoinColumn(name = "job_id"))
    @Column(name = "name")
    private Set<String> skills = new LinkedHashSet<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "job_evaluators",
            joinColumns = @JoinColumn(name = "job_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id"))
    private Set<User> evaluators = new HashSet<>();

    /** Membres qui suivent l'offre : ils reçoivent ses notifications comme l'équipe qui la gère. */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "job_followers",
            joinColumns = @JoinColumn(name = "job_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id"))
    @org.hibernate.annotations.BatchSize(size = 50)
    private Set<User> followers = new HashSet<>();

    @PreUpdate
    void touch() {
        this.updatedAt = LocalDateTime.now();
    }
}