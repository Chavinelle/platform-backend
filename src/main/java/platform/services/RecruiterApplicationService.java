package platform.services;

import jakarta.persistence.criteria.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.request.ApplicationFilters;
import platform.dto.response.*;
import platform.entities.*;
import platform.enums.ApplicationDocumentKind;
import platform.enums.ApplicationStatus;
import platform.enums.RecruiterApplicationSort;
import platform.exception.BusinessException;
import platform.exception.ForbiddenActionException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.*;
import platform.security.Actor;
import platform.storage.FileDownload;
import platform.storage.FileStorageService;

import java.util.*;
import java.util.stream.Collectors;

/** Candidatures vues par l'entreprise (RG3 : uniquement celles de ses propres offres). */
@Service
@RequiredArgsConstructor
public class RecruiterApplicationService {

    private static final String APPLICATIONS_FOLDER = "applications";
    private static final int MAX_WORDS = 5;
    private static final int MAX_SKILLS = 5;
    private static final int MAX_BOARD_CARDS = 500;

    private final JobRepository jobRepository;
    private final ApplicationRepository applicationRepository;
    private final ApplicationDocumentRepository documentRepository;
    private final SkillRepository skillRepository;
    private final ExperienceRepository experienceRepository;
    private final EducationRepository educationRepository;
    private final LanguageRepository languageRepository;
    private final ApplicationAnswerRepository answerRepository;
    private final ApplicationHistoryRepository historyRepository;
    private final EvaluationRepository evaluationRepository;
    private final ApplicationAnswerReader answerReader;
    private final PipelineService pipelineService;
    private final FileStorageService storage;

    // =================== Liste par offre ===================

    @Transactional(readOnly = true)
    public PageResponse<RecruiterApplicationItem> list(Actor actor, Long jobId, ApplicationFilters f, int page, int size) {
        Job job = findJob(actor, jobId);
        Page<Application> result = applicationRepository.findAll(specFor(job, f),
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50)));
        return new PageResponse<>(toItems(actor, job, result.getContent()),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    // =================== Liste de l'entreprise (toutes offres) ===================

    /**
     * Toutes les candidatures reçues par l'entreprise, la plus récente d'abord.
     * Un manager ne voit que celles des offres qui lui sont assignées (même règle que pour une offre).
     * Recherche : nom, e-mail, titre du profil, compétence ou intitulé de l'offre.
     */
    @Transactional(readOnly = true)
    public PageResponse<CompanyApplicationItem> listAll(Actor actor, String q, Long jobId, ApplicationStatus status,
                                                        int page, int size) {
        if (q != null && q.length() > 100) {
            throw new BusinessException("La recherche est trop longue (100 caractères maximum)");
        }
        List<String> words = words(q);
        Long companyId = actor.companyId();
        boolean managerOnly = actor.limitedToOwnJobs();
        Long me = actor.userId();

        Specification<Application> spec = (root, query, cb) -> {
            Join<Application, Job> job = root.join("job");
            Join<Application, CandidateProfile> candidate = root.join("candidate");
            List<Predicate> p = new ArrayList<>();
            p.add(cb.equal(job.get("company").get("id"), companyId));
            if (jobId != null) p.add(cb.equal(job.get("id"), jobId));
            if (status != null) p.add(cb.equal(root.get("status"), status));
            if (managerOnly) {
                Subquery<Long> evaluator = query.subquery(Long.class);
                Root<Job> j = evaluator.from(Job.class);
                Join<Job, User> ev = j.join("evaluators");
                evaluator.select(j.get("id")).where(cb.equal(j.get("id"), job.get("id")), cb.equal(ev.get("id"), me));
                p.add(cb.or(
                        cb.equal(job.get("createdBy").get("id"), me),
                        cb.equal(job.join("manager", JoinType.LEFT).get("id"), me),
                        cb.exists(evaluator)));
            }
            for (String word : words) {
                String pattern = likePattern(word);
                Subquery<Long> skills = query.subquery(Long.class);
                Root<Skill> s = skills.from(Skill.class);
                skills.select(s.get("id")).where(
                        cb.equal(s.get("profile").get("id"), candidate.get("id")),
                        cb.like(cb.lower(s.get("name")), pattern, '\\'));
                p.add(cb.or(
                        cb.like(cb.lower(candidate.get("firstName")), pattern, '\\'),
                        cb.like(cb.lower(candidate.get("lastName")), pattern, '\\'),
                        cb.like(cb.lower(candidate.get("user").get("email")), pattern, '\\'),
                        cb.like(cb.lower(candidate.get("headline")), pattern, '\\'),
                        cb.like(cb.lower(job.get("title")), pattern, '\\'),
                        cb.exists(skills)));
            }
            if (query.getResultType() != Long.class && query.getResultType() != long.class) {
                query.orderBy(cb.desc(root.get("appliedAt")), cb.desc(root.get("id")));
            }
            return cb.and(p.toArray(new Predicate[0]));
        };

        Page<Application> result = applicationRepository.findAll(spec,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50)));
        List<Application> apps = result.getContent();
        Map<Long, ApplicationDocument> cvs = apps.isEmpty() ? Map.of() : documentRepository.findByApplicationIdInAndKind(
                        apps.stream().map(Application::getId).toList(), ApplicationDocumentKind.CV).stream()
                .collect(Collectors.toMap(d -> d.getApplication().getId(), d -> d, (a, b) -> a));
        List<CompanyApplicationItem> items = apps.stream().map(a -> {
            CandidateProfile c = a.getCandidate();
            PipelineStage stage = a.getStage();
            ApplicationDocument cv = cvs.get(a.getId());
            return new CompanyApplicationItem(
                    a.getId(), c.getId(), c.getFirstName() + " " + c.getLastName(), c.getUser().getEmail(),
                    c.getHeadline(), c.getCity(), c.getCountry(),
                    a.getJob().getId(), a.getJob().getTitle(),
                    a.getStatus(),
                    stage == null ? null : stage.getName(),
                    stage == null ? null : stage.getColor(),
                    a.getSource(), a.getAppliedAt(),
                    cv == null ? null : new ApplicationDocumentView(cv.getId(), cv.getKind(), cv.getOriginalName(), cv.getSizeBytes()));
        }).toList();
        return new PageResponse<>(items, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    /** Recherche commune à la liste et à l'export (mêmes filtres, même tri). */
    Specification<Application> specFor(Job job, ApplicationFilters f) {
        if (f.q() != null && f.q().length() > 100) {
            throw new BusinessException("La recherche est trop longue (100 caractères maximum)");
        }
        List<String> words = words(f.q());
        RecruiterApplicationSort order = f.sort() == null ? RecruiterApplicationSort.RECENT : f.sort();
        ApplicationStatus status = f.status();
        Long stageId = f.stageId();
        Boolean knockout = f.knockout();
        Integer minRating = f.minRating();
        String tag = f.tag();

        return (root, query, cb) -> {
            Join<Application, CandidateProfile> candidate = root.join("candidate");
            List<Predicate> p = new ArrayList<>();
            p.add(cb.equal(root.get("job").get("id"), job.getId()));
            if (status != null) p.add(cb.equal(root.get("status"), status));
            if (stageId != null) p.add(cb.equal(root.get("stage").get("id"), stageId));
            if (knockout != null) p.add(cb.equal(root.get("knockoutFlagged"), knockout));
            if (minRating != null) p.add(cb.greaterThanOrEqualTo(root.get("rating"), minRating.shortValue()));
            if (tag != null && !tag.isBlank()) {
                Join<Application, String> t = root.join("tags");
                p.add(cb.equal(cb.lower(t), tag.trim().toLowerCase()));
            }

            // ---- mots-clés : nom, titre du profil ou compétence ----
            for (String word : words) {
                String pattern = likePattern(word);
                Subquery<Long> skills = query.subquery(Long.class);
                Root<Skill> s = skills.from(Skill.class);
                skills.select(s.get("id")).where(
                        cb.equal(s.get("profile").get("id"), candidate.get("id")),
                        cb.like(cb.lower(s.get("name")), pattern, '\\'));

                p.add(cb.or(
                        cb.like(cb.lower(candidate.get("firstName")), pattern, '\\'),
                        cb.like(cb.lower(candidate.get("lastName")), pattern, '\\'),
                        cb.like(cb.lower(candidate.get("headline")), pattern, '\\'),
                        cb.exists(skills)));
            }

            // ---- tri (pas pour la requête de comptage) ----
            if (query.getResultType() != Long.class && query.getResultType() != long.class) {
                List<Order> orders = switch (order) {
                    case OLDEST -> List.of(cb.asc(root.get("appliedAt")));
                    case NAME -> List.of(cb.asc(cb.lower(candidate.get("lastName"))),
                            cb.asc(cb.lower(candidate.get("firstName"))));
                    case RECENT -> List.of(cb.desc(root.get("appliedAt")));
                    case BEST_RATED -> List.of(cb.desc(cb.coalesce(root.get("rating"), (short) 0)),   // non notées en dernier
                            cb.desc(root.get("appliedAt")));
                };
                List<Order> all = new ArrayList<>(orders);
                all.add(cb.desc(root.get("id")));                     // ordre stable entre deux pages
                query.orderBy(all);
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
    }

    // =================== Tableau Kanban ===================

    @Transactional                                       // le pipeline peut être créé à la volée (offre ancienne)
    public JobBoardResponse board(Actor actor, Long jobId) {
        Job job = findJob(actor, jobId);
        List<StageResponse> stages = pipelineService.getJobPipeline(actor, jobId);
        List<Application> apps = applicationRepository.findByJobIdOrderByAppliedAtDesc(
                jobId, PageRequest.of(0, MAX_BOARD_CARDS));
        long total = applicationRepository.countByJobId(jobId);
        return new JobBoardResponse(job.getId(), job.getTitle(), canManage(actor),
                stages, toItems(actor, job, apps), total, total > apps.size());
    }

    // =================== Fiche candidat ===================

    @Transactional(readOnly = true)
    public RecruiterApplicationDetail get(Actor actor, Long id) {
        Application a = findApplication(actor, id);
        Job job = a.getJob();
        PipelineStage stage = a.getStage();

        List<RecruiterAnswerView> answers = answerRepository.findByApplicationIdOrderBySortOrderAsc(id).stream()
                .map(x -> new RecruiterAnswerView(x.getQuestionLabel(), answerReader.values(x), x.isKnockoutFailed()))
                .toList();

        List<ApplicationDocumentView> documents = documentRepository.findByApplicationId(id).stream()
                .map(d -> new ApplicationDocumentView(d.getId(), d.getKind(), d.getOriginalName(), d.getSizeBytes()))
                .toList();

        List<RecruiterHistoryEntry> history = historyRepository.findByApplicationIdOrderByCreatedAtAsc(id).stream()
                .map(h -> new RecruiterHistoryEntry(h.getCreatedAt(),
                        h.getFromStageName(), h.getToStageName(), h.getFromStatus(), h.getToStatus(),
                        h.getAuthor() == null ? null : h.getAuthor().getFirstName() + " " + h.getAuthor().getLastName(),
                        h.getReason(), h.getCandidateMessage()))
                .toList();

        return new RecruiterApplicationDetail(
                a.getId(), job.getId(), job.getTitle(),
                a.getStatus(),
                stage == null ? null : stage.getId(),
                stage == null ? null : stage.getName(),
                stage == null ? null : stage.getColor(),
                a.getSource(), a.isKnockoutFlagged(),
                rating(a), new ArrayList<>(a.getTags()),
                a.getAppliedAt(), a.getUpdatedAt(), a.getWithdrawnAt(),
                snapshot(a.getCandidate()),
                a.getCoverLetter(), answers, documents, history,
                canManage(actor));
    }

    /** Une candidature donne accès au profil, quelle que soit sa visibilité publique. */
    private CandidateSnapshot snapshot(CandidateProfile c) {
        Long profileId = c.getId();
        return new CandidateSnapshot(
                profileId, c.getFirstName(), c.getLastName(), c.getUser().getEmail(), c.getPhone(),
                c.getCity(), c.getCountry(), c.getHeadline(), c.getSummary(),
                c.getLinkedinUrl(), c.getGithubUrl(), c.getPortfolioUrl(),
                experienceRepository.findByProfileIdOrderByStartDateDesc(profileId).stream()
                        .map(e -> new ExperienceResponse(e.getId(), e.getJobTitle(), e.getCompanyName(), e.getLocation(),
                                e.getStartDate(), e.getEndDate(), e.isCurrentJob(), e.getDescription()))
                        .toList(),
                educationRepository.findByProfileIdOrderByStartDateDesc(profileId).stream()
                        .map(e -> new EducationResponse(e.getId(), e.getDegree(), e.getInstitution(), e.getFieldOfStudy(),
                                e.getStartDate(), e.getEndDate(), e.getDescription()))
                        .toList(),
                skillRepository.findByProfileIdOrderByNameAsc(profileId).stream()
                        .map(s -> new SkillResponse(s.getId(), s.getName(), s.getLevel()))
                        .toList(),
                languageRepository.findByProfileIdOrderByNameAsc(profileId).stream()
                        .map(l -> new LanguageResponse(l.getId(), l.getName(), l.getLevel()))
                        .toList());
    }

    // =================== Documents ===================

    @Transactional(readOnly = true)
    public FileDownload downloadDocument(Actor actor, Long applicationId, Long documentId) {
        Application a = findApplication(actor, applicationId);
        ApplicationDocument d = documentRepository.findByIdAndApplicationId(documentId, a.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Document introuvable"));
        return new FileDownload(storage.load(APPLICATIONS_FOLDER, d.getStoredName()), d.getOriginalName(), d.getContentType());
    }

    // =================== Accès ===================

    static final String NOT_ON_TEAM = "Vous ne faites pas partie de l'équipe de recrutement de cette offre";

    /**
     * L'offre doit appartenir à l'entreprise ; hors administrateur, on n'agit que sur les offres
     * dont on fait partie de l'équipe de recrutement.
     */
    Job findJob(Actor actor, Long jobId) {
        Job job = jobRepository.findByIdAndCompanyId(jobId, actor.companyId())
                .orElseThrow(() -> new ResourceNotFoundException("Offre introuvable"));
        ensureAssigned(actor, job);
        return job;
    }

    Application findApplication(Actor actor, Long applicationId) {
        Application a = applicationRepository.findByIdAndJobCompanyId(applicationId, actor.companyId())
                .orElseThrow(() -> new ResourceNotFoundException("Candidature introuvable"));
        ensureAssigned(actor, a.getJob());
        return a;
    }

    /** Faire avancer une candidature est réservé aux RH ; un manager consulte et donne son avis. */
    static boolean canManage(Actor actor) {
        return !actor.isManager();
    }

    /** Même règle que {@link #canAccess}, à partir de l'acteur connecté (statistiques, listes d'offres). */
    static boolean visibleTo(Actor actor, Job job) {
        return !actor.limitedToOwnJobs() || isAssigned(actor.userId(), job);
    }

    /** Un membre voit les candidatures de l'offre : administrateur de l'entreprise, ou membre de l'équipe de l'offre. */
    static boolean canAccess(User user, Job job) {
        return "ADMIN_ENTREPRISE".equals(user.getRole().getName()) || isAssigned(user.getId(), job);
    }

    /** Équipe de recrutement : créateur de l'offre, responsable du recrutement, évaluateurs. */
    static boolean isAssigned(Long userId, Job job) {
        return job.getCreatedBy().getId().equals(userId)
                || (job.getManager() != null && job.getManager().getId().equals(userId))
                || job.getEvaluators().stream().anyMatch(u -> u.getId().equals(userId));
    }

    private static void ensureAssigned(Actor actor, Job job) {
        if (!actor.limitedToOwnJobs()) return;
        if (!isAssigned(actor.userId(), job)) {
            throw new ForbiddenActionException(NOT_ON_TEAM);
        }
    }

    // =================== Outils ===================

    /** CV et compétences chargés en deux requêtes pour toute la liste. */
    private List<RecruiterApplicationItem> toItems(Actor actor, Job job, List<Application> apps) {
        if (apps.isEmpty()) return List.of();
        Set<Long> scoreVisible = scoreVisible(actor, job, apps.stream().map(Application::getId).toList());
        Map<Long, ApplicationDocument> cvs = documentRepository.findByApplicationIdInAndKind(
                        apps.stream().map(Application::getId).toList(), ApplicationDocumentKind.CV).stream()
                .collect(Collectors.toMap(d -> d.getApplication().getId(), d -> d, (a, b) -> a));
        Map<Long, List<String>> skills = skillRepository.findByProfileIdInOrderByNameAsc(
                        apps.stream().map(a -> a.getCandidate().getId()).distinct().toList()).stream()
                .collect(Collectors.groupingBy(s -> s.getProfile().getId(),
                        Collectors.mapping(Skill::getName, Collectors.toList())));
        return apps.stream().map(a -> toItem(a, cvs.get(a.getId()),
                skills.getOrDefault(a.getCandidate().getId(), List.of()), scoreVisible.contains(a.getId()))).toList();
    }

    /** RG10, pour toute une liste : candidatures dont ce membre peut voir le score global. */
    Set<Long> scoreVisible(Actor actor, Job job, List<Long> applicationIds) {
        Map<Long, List<Evaluation>> mine = evaluationRepository
                .findByEvaluatorIdAndApplicationIdIn(actor.userId(), applicationIds).stream()
                .collect(Collectors.groupingBy(e -> e.getApplication().getId()));
        return applicationIds.stream()
                .filter(id -> EvaluationService.othersVisible(actor, job, mine.getOrDefault(id, List.of())))
                .collect(Collectors.toSet());
    }

    private static RecruiterApplicationItem toItem(Application a, ApplicationDocument cv, List<String> skills,
                                                   boolean scoreVisible) {
        CandidateProfile c = a.getCandidate();
        PipelineStage stage = a.getStage();
        return new RecruiterApplicationItem(
                a.getId(), c.getId(), c.getFirstName() + " " + c.getLastName(), c.getHeadline(),
                c.getCity(), c.getCountry(), skills.stream().limit(MAX_SKILLS).toList(),
                a.getStatus(),
                stage == null ? null : stage.getId(),
                stage == null ? null : stage.getName(),
                stage == null ? null : stage.getColor(),
                a.getSource(), a.isKnockoutFlagged(), rating(a), new ArrayList<>(a.getTags()),
                a.getAppliedAt(), a.getUpdatedAt(),
                cv == null ? null : new ApplicationDocumentView(cv.getId(), cv.getKind(), cv.getOriginalName(), cv.getSizeBytes()),
                scoreVisible ? a.getScore() : null, !scoreVisible);
    }

    private static Integer rating(Application a) {
        return a.getRating() == null ? null : a.getRating().intValue();
    }

    private static List<String> words(String q) {
        if (q == null || q.isBlank()) return List.of();
        return Arrays.stream(q.trim().toLowerCase().split("\\s+"))
                .filter(w -> !w.isEmpty())
                .limit(MAX_WORDS)
                .toList();
    }

    private static String likePattern(String q) {
        String escaped = q.trim().toLowerCase()
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
