package platform.services;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.request.JobRequest;
import platform.dto.response.*;
import platform.entities.Department;
import platform.entities.Job;
import platform.entities.User;
import platform.enums.CompanyStatus;
import platform.enums.JobStatus;
import platform.enums.RemotePolicy;
import platform.enums.UserStatus;
import platform.exception.BusinessException;
import platform.exception.ForbiddenActionException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.CompanyRepository;
import platform.repositories.DepartmentRepository;
import platform.repositories.JobRepository;
import platform.repositories.UserRepository;
import platform.security.Actor;

import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class JobService {

    private final JobRepository jobRepository;
    private final CompanyRepository companyRepository;
    private final DepartmentRepository departmentRepository;
    private final UserRepository userRepository;
    private final PipelineService pipelineService;
    private final AppClock clock;

    // =================== Lecture ===================

    @Transactional(readOnly = true)
    public PageResponse<JobSummaryResponse> search(Actor actor, JobStatus status, String q, Pageable pageable) {
        Specification<Job> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(cb.equal(root.get("company").get("id"), actor.companyId()));
            p.add(cb.isFalse(root.get("template")));
            if (status != null) {
                p.add(cb.equal(root.get("status"), status));
            } else {
                p.add(cb.notEqual(root.get("status"), JobStatus.ARCHIVEE));   // les archives se demandent explicitement
            }
            if (q != null && !q.isBlank()) {
                p.add(cb.like(cb.lower(root.get("title")), likePattern(q), '\\'));
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
        Page<Job> page = jobRepository.findAll(spec, pageable);
        return new PageResponse<>(page.getContent().stream().map(j -> toSummary(j, actor)).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public JobDetailResponse get(Actor actor, Long id) {
        return toDetail(findOwned(actor, id), actor);
    }

    // =================== Écriture ===================

    @Transactional
    public JobDetailResponse create(Actor actor, JobRequest req) {
        Job job = new Job();
        job.setCompany(companyRepository.getReferenceById(actor.companyId()));
        job.setCreatedBy(userRepository.getReferenceById(actor.userId()));
        apply(job, req, actor.companyId());
        Job saved = jobRepository.save(job);
        pipelineService.createForJob(saved);          // copie du modèle de l'entreprise
        return toDetail(saved, actor);
    }

    @Transactional
    public JobDetailResponse update(Actor actor, Long id, JobRequest req) {
        Job job = findOwned(actor, id);
        ensureCanEdit(actor, job);
        boolean wasScheduled = isScheduled(job);
        apply(job, req, actor.companyId());
        if (job.getStatus() == JobStatus.PUBLIEE) {
            ensureRequiredFields(job);       // une offre publiée doit rester complète
            if (wasScheduled) {              // pas encore en ligne : la nouvelle date de programmation s'applique
                job.setPublishedAt(publicationDate(job));
            }
        }
        return toDetail(job, actor);
    }

    @Transactional
    public JobDetailResponse changeStatus(Actor actor, Long id, JobStatus target) {
        Job job = findOwned(actor, id);
        JobStatus current = job.getStatus();

        if (!JobWorkflow.canMove(current, target)) {
            throw new BusinessException("Changement de statut impossible : " + current + " → " + target);
        }
        if (!mayChange(actor, job, target)) {
            throw new ForbiddenActionException("Vous n'avez pas le droit d'effectuer ce changement de statut");
        }
        if (job.getModeratedAt() != null && target == JobStatus.PUBLIEE) {
            throw new BusinessException("Cette offre a été retirée par la modération : elle ne peut pas être republiée. "
                    + "Contactez l'administrateur de la plateforme.");
        }

        switch (target) {
            case EN_ATTENTE_VALIDATION -> ensureRequiredFields(job);
            case PUBLIEE -> publish(job);
            case CLOTUREE, POURVUE -> job.setClosedAt(clock.now());
            default -> { }
        }
        job.setStatus(target);
        return toDetail(job, actor);
    }

    @Transactional
    public void delete(Actor actor, Long id) {
        Job job = findOwned(actor, id);
        if (job.getStatus() != JobStatus.BROUILLON) {
            throw new BusinessException("Seul un brouillon peut être supprimé. Archivez l'offre à la place.");
        }
        if (actor.isManager() && !job.getCreatedBy().getId().equals(actor.userId())) {
            throw new ForbiddenActionException("Un manager ne peut supprimer que ses propres brouillons");
        }
        ensureOnTeam(actor, job);
        jobRepository.delete(job);
    }

    // =================== Règles ===================

    private void publish(Job job) {
        if (job.getCompany().getStatus() != CompanyStatus.VALIDEE) {
            throw new BusinessException(
                    "Votre entreprise doit être validée par un administrateur de la plateforme avant de publier une offre");
        }
        ensureRequiredFields(job);
        if (job.getDeadline() != null && job.getDeadline().isBefore(clock.today())) {
            throw new BusinessException("La date limite est dépassée : modifiez-la avant de publier");
        }
        if (job.getPublishedAt() == null) {   // première publication ; une réouverture garde la date d'origine
            job.setPublishedAt(publicationDate(job));
        }
        job.setClosedAt(null);
    }

    /** Date de mise en ligne : la date programmée si elle est à venir, sinon maintenant. */
    private LocalDateTime publicationDate(Job job) {
        LocalDateTime now = clock.now();
        return job.getPublishAt() != null && job.getPublishAt().isAfter(now) ? job.getPublishAt() : now;
    }

    private void ensureRequiredFields(Job job) {
        List<String> missing = new ArrayList<>();
        if (isBlank(job.getDescription())) missing.add("description");
        if (job.getContractType() == null) missing.add("type de contrat");
        if (job.getRemotePolicy() != RemotePolicy.TELETRAVAIL && (isBlank(job.getCity()) || isBlank(job.getCountry()))) {
            missing.add("ville et pays");
        }
        if (!missing.isEmpty()) {
            throw new BusinessException("Champs obligatoires manquants : " + String.join(", ", missing));
        }
    }

    private void ensureCanEdit(Actor actor, Job job) {
        if (!JobWorkflow.isEditable(job.getStatus())) {
            throw new BusinessException("Cette offre n'est plus modifiable");
        }
        ensureOnTeam(actor, job);
        if (!canEdit(actor, job)) {
            throw new ForbiddenActionException("Un manager ne peut modifier que ses propres brouillons");
        }
    }

    /** Hors administrateur, seule l'équipe de recrutement de l'offre peut la modifier ou changer son statut. */
    private static void ensureOnTeam(Actor actor, Job job) {
        if (!RecruiterApplicationService.visibleTo(actor, job)) {
            throw new ForbiddenActionException(RecruiterApplicationService.NOT_ON_TEAM);
        }
    }

    private boolean canEdit(Actor actor, Job job) {
        if (!JobWorkflow.isEditable(job.getStatus())) return false;
        if (!RecruiterApplicationService.visibleTo(actor, job)) return false;
        return !actor.isManager() || isOwnDraft(actor, job);
    }

    private boolean mayChange(Actor actor, Job job, JobStatus target) {
        if (!JobWorkflow.canMove(job.getStatus(), target)) return false;
        if (!RecruiterApplicationService.visibleTo(actor, job)) return false;
        if (!actor.isManager()) return true;
        // un manager peut seulement soumettre son propre brouillon à validation
        return target == JobStatus.EN_ATTENTE_VALIDATION && isOwnDraft(actor, job);
    }

    private boolean isOwnDraft(Actor actor, Job job) {
        return job.getStatus() == JobStatus.BROUILLON && job.getCreatedBy().getId().equals(actor.userId());
    }

    // =================== Copie de la requête vers l'entité ===================

    private void apply(Job job, JobRequest req, Long companyId) {
        if (req.salaryMin() != null && req.salaryMax() != null && req.salaryMax().compareTo(req.salaryMin()) < 0) {
            throw new BusinessException("Le salaire maximum doit être supérieur ou égal au minimum");
        }

        job.setTitle(req.title().trim());
        job.setDescription(clean(req.description()));
        job.setMissions(clean(req.missions()));
        job.setRequiredProfile(clean(req.requiredProfile()));
        job.setBenefits(clean(req.benefits()));
        job.setContractType(req.contractType());
        job.setExperienceLevel(req.experienceLevel());
        job.setCity(clean(req.city()));
        job.setCountry(clean(req.country()));
        job.setRemotePolicy(req.remotePolicy() == null ? RemotePolicy.SUR_SITE : req.remotePolicy());
        job.setSalaryMin(req.salaryMin());
        job.setSalaryMax(req.salaryMax());
        String currency = clean(req.salaryCurrency());
        job.setSalaryCurrency(currency == null ? null : currency.toUpperCase());
        job.setPositionsCount(req.positionsCount() == null ? 1 : req.positionsCount());
        job.setDeadline(req.deadline());
        job.setPublishAt(req.publishAt());

        Department department = null;
        if (req.departmentId() != null) {
            department = departmentRepository.findByIdAndCompanyId(req.departmentId(), companyId)
                    .orElseThrow(() -> new BusinessException("Service invalide"));
        }
        job.setDepartment(department);

        job.setManager(req.managerId() == null ? null
                : activeMember(req.managerId(), companyId, "Responsable de recrutement invalide"));

        Set<User> evaluators = new LinkedHashSet<>();
        if (req.evaluatorIds() != null) {
            for (Long evaluatorId : new LinkedHashSet<>(req.evaluatorIds())) {
                evaluators.add(activeMember(evaluatorId, companyId, "Évaluateur invalide"));
            }
        }
        job.getEvaluators().clear();
        job.getEvaluators().addAll(evaluators);

        Map<String, String> skills = new LinkedHashMap<>();     // sans doublon, sans tenir compte de la casse
        if (req.skills() != null) {
            for (String skill : req.skills()) {
                String s = skill.trim();
                if (!s.isEmpty()) skills.putIfAbsent(s.toLowerCase(), s);
            }
        }
        job.getSkills().clear();
        job.getSkills().addAll(skills.values());
    }

    private User activeMember(Long userId, Long companyId, String message) {
        return userRepository.findByIdAndCompanyId(userId, companyId)
                .filter(u -> u.getStatus() == UserStatus.ACTIF)
                .orElseThrow(() -> new BusinessException(message));
    }

    private Job findOwned(Actor actor, Long id) {
        return jobRepository.findByIdAndCompanyId(id, actor.companyId())
                .orElseThrow(() -> new ResourceNotFoundException("Offre introuvable"));
    }

    // =================== Outils ===================

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String clean(String s) {
        return isBlank(s) ? null : s.trim();
    }

    private static String likePattern(String q) {
        String escaped = q.trim().toLowerCase()
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }

    private boolean isScheduled(Job j) {
        return j.getStatus() == JobStatus.PUBLIEE && j.getPublishedAt() != null
                && j.getPublishedAt().isAfter(clock.now());
    }

    private static String fullName(User u) {
        return u.getFirstName() + " " + u.getLastName();
    }

    // =================== Suivre une offre ===================

    /** Suivre (ou ne plus suivre) une offre : ses notifications arrivent alors comme à l'équipe qui la gère. */
    @Transactional
    public JobDetailResponse follow(Actor actor, Long id, boolean follow) {
        Job job = findOwned(actor, id);
        ensureOnTeam(actor, job);
        if (follow) job.getFollowers().add(userRepository.getReferenceById(actor.userId()));
        else job.getFollowers().removeIf(u -> u.getId().equals(actor.userId()));
        return toDetail(job, actor);
    }

    private static boolean following(Job j, Actor actor) {
        return j.getFollowers().stream().anyMatch(u -> u.getId().equals(actor.userId()));
    }

    /** Prévenu d'office : créateur de l'offre, manager désigné ou administrateur de l'entreprise. */
    private static boolean autoNotified(Job j, Actor actor) {
        return "ADMIN_ENTREPRISE".equals(actor.role())
                || (j.getCreatedBy() != null && j.getCreatedBy().getId().equals(actor.userId()))
                || (j.getManager() != null && j.getManager().getId().equals(actor.userId()));
    }

    private JobSummaryResponse toSummary(Job j, Actor actor) {
        List<JobStatus> transitions = JobWorkflow.next(j.getStatus()).stream()
                .filter(t -> mayChange(actor, j, t))
                .filter(t -> j.getModeratedAt() == null || t != JobStatus.PUBLIEE)   // retirée par la modération
                .sorted().toList();
        return new JobSummaryResponse(j.getId(), j.getTitle(),
                j.getDepartment() == null ? null : j.getDepartment().getName(),
                j.getContractType(), j.getCity(), j.getCountry(), j.getStatus(), j.getDeadline(),
                j.getPublishedAt(), isScheduled(j), j.getViewsCount(),
                fullName(j.getCreatedBy()), j.getUpdatedAt(),
                canEdit(actor, j), transitions, j.getModeratedAt(), j.getModerationReason(),
                RecruiterApplicationService.visibleTo(actor, j), following(j, actor), autoNotified(j, actor));
    }

    private JobDetailResponse toDetail(Job j, Actor actor) {
        List<JobStatus> transitions = JobWorkflow.next(j.getStatus()).stream()
                .filter(t -> mayChange(actor, j, t))
                .filter(t -> j.getModeratedAt() == null || t != JobStatus.PUBLIEE)   // retirée par la modération
                .sorted().toList();
        List<PersonRef> evaluators = j.getEvaluators().stream()
                .map(u -> new PersonRef(u.getId(), fullName(u))).toList();

        return new JobDetailResponse(
                j.getId(), j.getTitle(),
                j.getDepartment() == null ? null : j.getDepartment().getId(),
                j.getDepartment() == null ? null : j.getDepartment().getName(),
                j.getDescription(), j.getMissions(), j.getRequiredProfile(), j.getBenefits(),
                j.getContractType(), j.getExperienceLevel(), j.getCity(), j.getCountry(), j.getRemotePolicy(),
                j.getSalaryMin(), j.getSalaryMax(), j.getSalaryCurrency(),
                j.getPositionsCount(), j.getDeadline(), j.getPublishAt(),
                j.getStatus(), j.getPublishedAt(), isScheduled(j), j.getClosedAt(),
                j.getViewsCount(), new ArrayList<>(j.getSkills()),
                j.getManager() == null ? null : new PersonRef(j.getManager().getId(), fullName(j.getManager())),
                evaluators, fullName(j.getCreatedBy()), j.getCreatedAt(), j.getUpdatedAt(),
                canEdit(actor, j), transitions, j.getModeratedAt(), j.getModerationReason(),
                following(j, actor), autoNotified(j, actor), RecruiterApplicationService.visibleTo(actor, j));
    }
}