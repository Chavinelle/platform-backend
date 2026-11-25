package platform.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Immutable;
import platform.enums.AuditAction;

import java.time.LocalDateTime;

/** Entrée du journal d'audit : jamais modifiée (entité immuable, et protégée par un déclencheur en base). */
@Entity @Table(name = "audit_logs")
@Immutable
@Getter @Setter @NoArgsConstructor
public class AuditLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false) private LocalDateTime occurredAt;
    private Long actorId;
    private String actorEmail;
    private String actorRole;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AuditAction action;

    private String targetType;
    private Long targetId;
    private Long companyId;
    private String detail;
    private String ipHash;
}
