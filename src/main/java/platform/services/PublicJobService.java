package platform.services;

import jakarta.persistence.criteria.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.request.PublicJobQuery;
import platform.dto.response.*;
import platform.entities.Company;
import platform.entities.Job;
import platform.enums.CompanyStatus;
import platform.enums.JobStatus;
import platform.enums.PublicJobSort;
import platform.exception.BusinessException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.JobQuestionRepository;
import platform.repositories.JobRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class PublicJobService {

    private static final int MAX_WORDS = 5;
    private static final int EXCERPT_LENGTH = 220;

    private final JobRepository jobRepository;
    private final JobQuestionRepository questionRepository;
    private final AppClock clock;

    @Transactional(readOnly = true)
    public PageResponse<PublicJobSummary> search(PublicJobQuery f, int page, int size) {
        validate(f);
        LocalDateTime now = clock.now();
        LocalDate today = clock.today();
        List<String> words = words(f.q());

        Specification<Job> spec = (root, query, cb) -> {
            // ---- visibilité publique (RG2, RG4) ----
            Join<Job, Company> company = root.join("company");
            List<Predicate> p = new ArrayList<>(PublicJobVisibility.predicates(root, company, cb, now, today));

            // ---- mots-clés : chaque mot doit être trouvé quelque part ----
            for (String word : words) {
                String pattern = likePattern(word);
                Subquery<Long> skills = query.subquery(Long.class);
                Root<Job> sr = skills.from(Job.class);
                Join<Job, String> skill = sr.join("skills");
                skills.select(sr.get("id")).where(
                        cb.equal(sr.get("id"), root.get("id")),
                        cb.like(cb.lower(skill), pattern, '\\'));

                p.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern, '\\'),
                        cb.like(cb.lower(company.get("name")), pattern, '\\'),
                        cb.exists(skills)));
            }

            // ---- filtres ----
            if (notBlank(f.city())) p.add(cb.like(cb.lower(root.get("city")), likePattern(f.city()), '\\'));
            if (notBlank(f.country())) p.add(cb.like(cb.lower(root.get("country")), likePattern(f.country()), '\\'));
            if (notBlank(f.sector())) p.add(cb.like(cb.lower(company.get("sector")), likePattern(f.sector()), '\\'));
            if (f.contractType() != null && !f.contractType().isEmpty()) p.add(root.get("contractType").in(f.contractType()));
            if (f.experienceLevel() != null && !f.experienceLevel().isEmpty()) p.add(root.get("experienceLevel").in(f.experienceLevel()));
            if (f.remotePolicy() != null && !f.remotePolicy().isEmpty()) p.add(root.get("remotePolicy").in(f.remotePolicy()));
            if (f.salaryMin() != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("salaryMax"), f.salaryMin()));
                p.add(cb.equal(root.get("salaryCurrency"), f.currency().trim().toUpperCase()));
            }
            if (f.postedWithinDays() != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("publishedAt"), now.minusDays(f.postedWithinDays())));
            }
            if (f.companyId() != null) p.add(cb.equal(company.get("id"), f.companyId()));

            // ---- tri (pas pour la requête de comptage) ----
            if (query.getResultType() != Long.class && query.getResultType() != long.class) {
                List<Order> orders = new ArrayList<>();
                if (f.sort() == PublicJobSort.RELEVANCE && !words.isEmpty()) {
                    Expression<Integer> titleMatch = cb.<Integer>selectCase()
                            .when(cb.like(cb.lower(root.get("title")), likePattern(words.get(0)), '\\'), 0)
                            .otherwise(1);
                    orders.add(cb.asc(titleMatch));
                }
                orders.add(cb.desc(root.get("publishedAt")));
                orders.add(cb.desc(root.get("id")));
                query.orderBy(orders);
            }
            return cb.and(p.toArray(new Predicate[0]));
        };

        Page<Job> result = jobRepository.findAll(spec,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50)));
        return new PageResponse<>(result.getContent().stream().map(PublicJobService::toSummary).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public PublicFiltersResponse filters() {
        LocalDateTime now = clock.now();
        LocalDate today = clock.today();
        return new PublicFiltersResponse(
                jobRepository.visibleSectors(now, today), jobRepository.visibleCountries(now, today));
    }

    // =================== Outils ===================

    private static void validate(PublicJobQuery f) {
        if (f.q() != null && f.q().length() > 100) {
            throw new BusinessException("La recherche est trop longue (100 caractères maximum)");
        }
        if (f.salaryMin() != null && !notBlank(f.currency())) {
            throw new BusinessException("Indiquez la devise pour filtrer par salaire");
        }
        if (f.postedWithinDays() != null && (f.postedWithinDays() < 1 || f.postedWithinDays() > 365)) {
            throw new BusinessException("La période de publication doit être comprise entre 1 et 365 jours");
        }
    }

    private static List<String> words(String q) {
        if (!notBlank(q)) return List.of();
        return Arrays.stream(q.trim().toLowerCase().split("\\s+"))
                .filter(w -> !w.isEmpty())
                .limit(MAX_WORDS)
                .toList();
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    /** Motif LIKE "contient", où % et _ saisis par l'utilisateur sont des caractères ordinaires. */
    private static String likePattern(String value) {
        String escaped = value.trim().toLowerCase()
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }

    private static String excerpt(String description) {
        if (description == null) return null;
        String flat = description.replaceAll("\\s+", " ").trim();
        return flat.length() <= EXCERPT_LENGTH ? flat : flat.substring(0, EXCERPT_LENGTH).trim() + "…";
    }

    private static PublicJobSummary toSummary(Job j) {
        Company c = j.getCompany();
        return new PublicJobSummary(
                j.getId(), j.getTitle(),
                c.getId(), c.getName(), c.getSector(), c.getLogoPath() != null,
                j.getCity(), j.getCountry(),
                j.getContractType(), j.getExperienceLevel(), j.getRemotePolicy(),
                j.getSalaryMin(), j.getSalaryMax(), j.getSalaryCurrency(),
                j.getDeadline(), j.getPublishedAt(),
                new ArrayList<>(j.getSkills()), excerpt(j.getDescription()));
    }

    @Transactional(readOnly = true)
    public PublicJobDetail get(Long id) {
        return toDetail(findVisible(id));
    }

    /** Une offre visible par le public, sinon 404. Réutilisée par le dépôt de candidature (4.5). */
    @Transactional(readOnly = true)
    public Job findVisible(Long id) {
        LocalDateTime now = clock.now();
        LocalDate today = clock.today();
        Specification<Job> spec = (root, query, cb) -> {
            Join<Job, Company> company = root.join("company");
            List<Predicate> p = new ArrayList<>(PublicJobVisibility.predicates(root, company, cb, now, today));
            p.add(cb.equal(root.get("id"), id));
            return cb.and(p.toArray(new Predicate[0]));
        };
        return jobRepository.findOne(spec).orElseThrow(() -> new ResourceNotFoundException("Offre introuvable"));
    }

    private PublicJobDetail toDetail(Job j) {
        Company c = j.getCompany();
        return new PublicJobDetail(
                j.getId(), j.getTitle(),
                new PublicCompanyCard(c.getId(), c.getName(), c.getSector(), c.getSize(),
                        c.getCountry(), c.getCity(), c.getLogoPath() != null),
                j.getDescription(), j.getMissions(), j.getRequiredProfile(), j.getBenefits(),
                j.getContractType(), j.getExperienceLevel(), j.getCity(), j.getCountry(), j.getRemotePolicy(),
                j.getSalaryMin(), j.getSalaryMax(), j.getSalaryCurrency(),
                j.getPositionsCount(), j.getDeadline(), j.getPublishedAt(),
                new ArrayList<>(j.getSkills()), (int) questionRepository.countByJobId(j.getId()));
    }
}