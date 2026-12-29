package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.request.StageRequest;
import platform.dto.response.StageResponse;
import platform.entities.Company;
import platform.entities.Job;
import platform.entities.PipelineStage;
import platform.enums.JobStatus;
import platform.enums.StageKind;
import platform.exception.BusinessException;
import platform.exception.ForbiddenActionException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.ApplicationRepository;
import platform.repositories.CompanyRepository;
import platform.repositories.JobRepository;
import platform.repositories.PipelineStageRepository;
import platform.security.Actor;

import java.util.*;

@Service
@RequiredArgsConstructor
public class PipelineService {

    private static final int MIN_STAGES = 3;
    private static final int MAX_STAGES = 15;
    private static final String DEFAULT_COLOR = "#64748b";
    private final ApplicationRepository applicationRepository;

    private record DefaultStage(String name, StageKind kind, String color) {}

    private static final List<DefaultStage> DEFAULTS = List.of(
            new DefaultStage("Nouvelle candidature", StageKind.ENTREE, "#64748b"),
            new DefaultStage("Présélection", StageKind.STANDARD, "#3b82f6"),
            new DefaultStage("Entretien téléphonique", StageKind.STANDARD, "#06b6d4"),
            new DefaultStage("Test technique", StageKind.STANDARD, "#8b5cf6"),
            new DefaultStage("Entretien RH / technique", StageKind.STANDARD, "#f59e0b"),
            new DefaultStage("Entretien final", StageKind.STANDARD, "#f97316"),
            new DefaultStage("Proposition", StageKind.STANDARD, "#14b8a6"),
            new DefaultStage("Embauché", StageKind.EMBAUCHE, "#22c55e"),
            new DefaultStage("Rejeté / Désisté", StageKind.REJET, "#ef4444"));

    private final PipelineStageRepository stageRepository;
    private final CompanyRepository companyRepository;
    private final JobRepository jobRepository;

    // =================== Modèle de l'entreprise ===================

    @Transactional
    public List<StageResponse> getCompanyPipeline(Actor actor) {
        return toResponses(ensureCompanyTemplate(actor.companyId()));
    }

    @Transactional
    public List<StageResponse> replaceCompanyPipeline(Actor actor, List<StageRequest> requests) {
        if (actor.isManager()) {
            throw new ForbiddenActionException("Seuls l'administrateur et les recruteurs peuvent modifier le modèle");
        }
        List<PipelineStage> existing = ensureCompanyTemplate(actor.companyId());
        Company company = companyRepository.getReferenceById(actor.companyId());
        return toResponses(sync(existing, requests, company, null));
    }

    // =================== Pipeline d'une offre ===================

    @Transactional
    public List<StageResponse> getJobPipeline(Actor actor, Long jobId) {
        return toResponses(ensureJobPipeline(findJob(actor, jobId)));
    }

    @Transactional
    public List<StageResponse> replaceJobPipeline(Actor actor, Long jobId, List<StageRequest> requests) {
        Job job = findJob(actor, jobId);
        ensureEditable(actor, job);
        List<PipelineStage> existing = ensureJobPipeline(job);
        return toResponses(sync(existing, requests, job.getCompany(), job));
    }

    /** Appelé à la création d'une offre : copie le modèle de l'entreprise. */
    @Transactional
    public void createForJob(Job job) {
        ensureJobPipeline(job);
    }

    // =================== Création des étapes ===================

    private List<PipelineStage> ensureCompanyTemplate(Long companyId) {
        List<PipelineStage> stages = stageRepository.findByCompanyIdAndJobIsNullOrderBySortOrderAsc(companyId);
        if (!stages.isEmpty()) {
            return stages;
        }
        Company company = companyRepository.getReferenceById(companyId);
        List<PipelineStage> created = new ArrayList<>();
        for (int i = 0; i < DEFAULTS.size(); i++) {
            DefaultStage d = DEFAULTS.get(i);
            created.add(newStage(company, null, d.name(), d.color(), d.kind(), i));
        }
        return stageRepository.saveAll(created);
    }

    private List<PipelineStage> ensureJobPipeline(Job job) {
        List<PipelineStage> stages = stageRepository.findByJobIdOrderBySortOrderAsc(job.getId());
        if (!stages.isEmpty()) {
            return stages;
        }
        List<PipelineStage> template = ensureCompanyTemplate(job.getCompany().getId());
        List<PipelineStage> copies = new ArrayList<>();
        for (PipelineStage t : template) {
            copies.add(newStage(job.getCompany(), job, t.getName(), t.getColor(), t.getKind(), t.getSortOrder()));
        }
        return stageRepository.saveAll(copies);
    }

    private static PipelineStage newStage(Company company, Job job, String name, String color,
                                          StageKind kind, int order) {
        PipelineStage s = new PipelineStage();
        s.setCompany(company);
        s.setJob(job);
        s.setName(name);
        s.setColor(color);
        s.setKind(kind);
        s.setSortOrder(order);
        return s;
    }

    // =================== Enregistrement d'une liste ===================

    private List<PipelineStage> sync(List<PipelineStage> existing, List<StageRequest> requests,
                                     Company company, Job job) {
        validate(existing, requests);

        Map<Long, PipelineStage> byId = new HashMap<>();
        existing.forEach(s -> byId.put(s.getId(), s));

        List<PipelineStage> result = new ArrayList<>();
        Set<Long> kept = new HashSet<>();

        for (int i = 0; i < requests.size(); i++) {
            StageRequest r = requests.get(i);
            PipelineStage s;
            if (r.id() == null) {
                s = newStage(company, job, r.name().trim(), DEFAULT_COLOR, StageKind.STANDARD, i);
            } else {
                s = byId.get(r.id());
                kept.add(r.id());
            }
            s.setName(r.name().trim());
            s.setColor(r.color() == null ? s.getColor() : r.color().toLowerCase());
            s.setSortOrder(i);
            if (s.getId() == null) {
                stageRepository.save(s);
            }
            result.add(s);
        }

        // étapes retirées : à la phase 5, on refusera de supprimer une étape qui contient des candidatures
        for (PipelineStage s : existing) {
            if (kept.contains(s.getId())) continue;
            if (applicationRepository.existsByStageId(s.getId())) {
                throw new BusinessException("L'étape « " + s.getName()
                        + " » contient des candidatures : déplacez-les avant de la supprimer");
            }
            stageRepository.delete(s);
        }

        stageRepository.flush();
        return result;
    }

    private void validate(List<PipelineStage> existing, List<StageRequest> requests) {
        int n = requests.size();
        if (n < MIN_STAGES || n > MAX_STAGES) {
            throw new BusinessException("Un pipeline contient entre " + MIN_STAGES + " et " + MAX_STAGES + " étapes");
        }

        Map<Long, PipelineStage> byId = new HashMap<>();
        existing.forEach(s -> byId.put(s.getId(), s));

        Set<Long> seenIds = new HashSet<>();
        Set<String> names = new HashSet<>();
        for (StageRequest r : requests) {
            if (!names.add(r.name().trim().toLowerCase())) {
                throw new BusinessException("Deux étapes portent le même nom : « " + r.name().trim() + " »");
            }
            if (r.id() != null) {
                if (!byId.containsKey(r.id())) {
                    throw new BusinessException("Étape inconnue pour ce pipeline");
                }
                if (!seenIds.add(r.id())) {
                    throw new BusinessException("La même étape apparaît deux fois dans la liste");
                }
            }
        }

        // les trois étapes verrouillées doivent rester à leur place
        PipelineStage entry = special(existing, StageKind.ENTREE);
        PipelineStage hired = special(existing, StageKind.EMBAUCHE);
        PipelineStage rejected = special(existing, StageKind.REJET);

        requireAt(requests.get(0), entry, "en première position");
        requireAt(requests.get(n - 2), hired, "en avant-dernière position");
        requireAt(requests.get(n - 1), rejected, "en dernière position");
    }

    private static PipelineStage special(List<PipelineStage> stages, StageKind kind) {
        return stages.stream().filter(s -> s.getKind() == kind).findFirst()
                .orElseThrow(() -> new IllegalStateException("Pipeline incohérent : étape " + kind + " absente"));
    }

    private static void requireAt(StageRequest request, PipelineStage expected, String position) {
        if (!expected.getId().equals(request.id())) {
            throw new BusinessException("L'étape « " + expected.getName() + " » doit rester " + position);
        }
    }

    // =================== Droits et outils ===================

    private Job findJob(Actor actor, Long jobId) {
        return jobRepository.findByIdAndCompanyId(jobId, actor.companyId())
                .orElseThrow(() -> new ResourceNotFoundException("Offre introuvable"));
    }

    private void ensureEditable(Actor actor, Job job) {
        if (!JobWorkflow.isEditable(job.getStatus())) {
            throw new BusinessException("Cette offre n'est plus modifiable");
        }
        boolean ownDraft = job.getStatus() == JobStatus.BROUILLON
                && job.getCreatedBy().getId().equals(actor.userId());
        if (!RecruiterApplicationService.visibleTo(actor, job)) {
            throw new ForbiddenActionException(RecruiterApplicationService.NOT_ON_TEAM);
        }
        if (actor.isManager() && !ownDraft) {
            throw new ForbiddenActionException("Un manager ne peut modifier que ses propres brouillons");
        }
    }

    private static List<StageResponse> toResponses(List<PipelineStage> stages) {
        return stages.stream()
                .map(s -> new StageResponse(s.getId(), s.getName(), s.getSortOrder(), s.getColor(),
                        s.getKind(), s.getKind() != StageKind.STANDARD))
                .toList();
    }
}