package platform.services;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.response.AuditEntryView;
import platform.dto.response.PageResponse;
import platform.entities.AuditLog;
import platform.enums.AuditAction;
import platform.exception.BusinessException;
import platform.repositories.AuditLogRepository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Consultation du journal d'audit (super administrateur) et purge de conservation (12 mois). */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditQueryService {

    static final int RETENTION_MONTHS = 12;

    private final AuditLogRepository repository;
    private final AppClock clock;

    @Transactional(readOnly = true)
    public PageResponse<AuditEntryView> list(AuditAction action, String actor, Long companyId, LocalDate from, LocalDate to,
                                             int page, int size) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessException("La date de début doit précéder la date de fin");
        }
        Specification<AuditLog> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (action != null) p.add(cb.equal(root.get("action"), action));
            if (companyId != null) p.add(cb.equal(root.get("companyId"), companyId));
            if (actor != null && !actor.isBlank()) {
                p.add(cb.like(cb.lower(root.get("actorEmail")),
                        "%" + actor.trim().toLowerCase().replace("%", "\\%").replace("_", "\\_") + "%", '\\'));
            }
            if (from != null) p.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), from.atStartOfDay()));
            if (to != null) p.add(cb.lessThan(root.get("occurredAt"), to.plusDays(1).atStartOfDay()));
            return cb.and(p.toArray(new Predicate[0]));
        };
        Page<AuditLog> result = repository.findAll(spec, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id"))));
        return new PageResponse<>(result.getContent().stream().map(AuditQueryService::toView).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    /** Purge des entrées de plus de 12 mois (les seules que la base autorise à supprimer). */
    @Transactional
    public int purge() {
        int deleted = repository.purgeBefore(clock.now().minusMonths(RETENTION_MONTHS));
        if (deleted > 0) log.info("Journal d'audit : {} entrée(s) de plus de {} mois supprimée(s)", deleted, RETENTION_MONTHS);
        return deleted;
    }

    private static AuditEntryView toView(AuditLog a) {
        return new AuditEntryView(a.getId(), a.getOccurredAt(), a.getActorId(), a.getActorEmail(), a.getActorRole(),
                a.getAction(), a.getAction().label(), a.getTargetType(), a.getTargetId(), a.getCompanyId(), a.getDetail());
    }
}
