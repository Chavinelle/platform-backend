package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import platform.enums.ReferentialKind;

import java.time.LocalDateTime;

/** Entrée d'un référentiel (secteur, compétence ou ville). */
@Entity @Table(name = "referential_items")
@Getter @Setter @NoArgsConstructor
public class ReferentialItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReferentialKind kind;

    @Column(nullable = false) private String label;
    private boolean archived = false;
    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();

    @PreUpdate
    void touch() {
        this.updatedAt = LocalDateTime.now();
    }
}
