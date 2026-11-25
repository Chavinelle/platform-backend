package platform.services;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import platform.entities.Company;
import platform.entities.Job;
import platform.enums.CompanyStatus;
import platform.enums.JobStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** La définition d'une offre « visible par le public » (RG2 et RG4), à un seul endroit. */
public final class PublicJobVisibility {

    private PublicJobVisibility() {}

    public static List<Predicate> predicates(Root<Job> root, Join<Job, Company> company, CriteriaBuilder cb,
                                             LocalDateTime now, LocalDate today) {
        return List.of(
                cb.equal(root.get("status"), JobStatus.PUBLIEE),
                cb.isFalse(root.get("template")),
                cb.lessThanOrEqualTo(root.get("publishedAt"), now),
                cb.or(cb.isNull(root.get("deadline")), cb.greaterThanOrEqualTo(root.get("deadline"), today)),
                cb.equal(company.get("status"), CompanyStatus.VALIDEE),
                cb.isNull(root.get("moderatedAt")));
    }

    public static boolean isVisible(Job job, LocalDateTime now, LocalDate today) {
        return job.getStatus() == JobStatus.PUBLIEE
                && !job.isTemplate()
                && job.getPublishedAt() != null && !job.getPublishedAt().isAfter(now)
                && (job.getDeadline() == null || !job.getDeadline().isBefore(today))
                && job.getCompany().getStatus() == CompanyStatus.VALIDEE
                && job.getModeratedAt() == null;
    }
}