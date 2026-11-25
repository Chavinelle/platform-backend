package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.request.CriterionRequest;
import platform.dto.request.EvaluationTemplateRequest;
import platform.dto.response.CriterionResponse;
import platform.dto.response.EvaluationTemplateResponse;
import platform.entities.EvaluationCriterion;
import platform.entities.EvaluationTemplate;
import platform.exception.BusinessException;
import platform.exception.ConflictException;
import platform.exception.ForbiddenActionException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.CompanyRepository;
import platform.repositories.EvaluationRepository;
import platform.repositories.EvaluationTemplateRepository;
import platform.repositories.UserRepository;
import platform.security.Actor;

import java.util.List;
import java.util.Objects;

/**
 * Grilles d'évaluation de l'entreprise (7.2) : critères pondérés.
 * <ul>
 *   <li>Au premier usage, une « Grille standard » est créée avec les critères du cahier des charges.</li>
 *   <li>Une grille déjà utilisée garde ses critères : les modifier archive l'ancienne version et en crée
 *       une nouvelle, pour que les évaluations passées restent comparables.</li>
 *   <li>Supprimer une grille jamais utilisée la supprime vraiment ; une grille utilisée est archivée.</li>
 *   <li>Administrateur et recruteurs modifient ; un manager consulte.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class EvaluationTemplateService {

    private static final List<CriterionRequest> DEFAULT_CRITERIA = List.of(
            new CriterionRequest("Compétences techniques", "Maîtrise des savoir-faire attendus pour le poste", 25),
            new CriterionRequest("Communication", "Clarté, écoute, capacité à argumenter", 25),
            new CriterionRequest("Motivation", "Intérêt pour le poste et l'entreprise, projet professionnel", 25),
            new CriterionRequest("Culture d'entreprise", "Adhésion aux valeurs, travail en équipe", 25));

    private final EvaluationTemplateRepository templateRepository;
    private final EvaluationRepository evaluationRepository;
    private final CompanyRepository companyRepository;
    private final UserRepository userRepository;

    // =================== Lecture ===================

    @Transactional
    public List<EvaluationTemplateResponse> list(Actor actor, boolean includeArchived) {
        ensureStarterTemplate(actor);
        return templateRepository.findByCompanyIdOrderByNameAsc(actor.companyId()).stream()
                .filter(t -> includeArchived || !t.isArchived())
                .sorted((a, b) -> Boolean.compare(b.isDefaultTemplate(), a.isDefaultTemplate()))   // la grille par défaut en tête
                .map(t -> toResponse(t, false))
                .toList();
    }

    @Transactional(readOnly = true)
    public EvaluationTemplateResponse get(Actor actor, Long id) {
        return toResponse(find(actor, id), false);
    }

    // =================== Écriture ===================

    @Transactional
    public EvaluationTemplateResponse create(Actor actor, EvaluationTemplateRequest req) {
        ensureCanEdit(actor);
        String name = req.name().trim();
        ensureNameFree(actor.companyId(), name, null);
        EvaluationTemplate t = newTemplate(actor, name, clean(req.description()), req.criteria());
        // la première grille active devient la grille par défaut
        t.setDefaultTemplate(templateRepository.findByCompanyIdAndDefaultTemplateTrue(actor.companyId()).isEmpty());
        return toResponse(templateRepository.saveAndFlush(t), false);
    }

    @Transactional
    public EvaluationTemplateResponse update(Actor actor, Long id, EvaluationTemplateRequest req) {
        ensureCanEdit(actor);
        EvaluationTemplate t = find(actor, id);
        if (t.isArchived()) {
            throw new BusinessException("Restaurez d'abord cette grille pour la modifier");
        }
        String name = req.name().trim();
        ensureNameFree(actor.companyId(), name, t.getId());

        boolean criteriaChanged = !sameCriteria(t.getCriteria(), req.criteria());
        if (criteriaChanged && evaluationRepository.existsByTemplateId(t.getId())) {
            // nouvelle version : l'ancienne est archivée, la grille par défaut suit la nouvelle version
            boolean wasDefault = t.isDefaultTemplate();
            t.setArchived(true);
            t.setDefaultTemplate(false);
            templateRepository.flush();                          // libère le nom et la place de grille par défaut
            EvaluationTemplate next = newTemplate(actor, name, clean(req.description()), req.criteria());
            next.setDefaultTemplate(wasDefault);
            return toResponse(templateRepository.saveAndFlush(next), true);
        }

        t.setName(name);
        t.setDescription(clean(req.description()));
        if (criteriaChanged) {
            t.getCriteria().clear();
            templateRepository.flush();
            addCriteria(t, req.criteria());
        }
        return toResponse(templateRepository.saveAndFlush(t), false);
    }

    @Transactional
    public EvaluationTemplateResponse makeDefault(Actor actor, Long id) {
        ensureCanEdit(actor);
        EvaluationTemplate t = find(actor, id);
        if (t.isArchived()) {
            throw new BusinessException("Une grille archivée ne peut pas être la grille par défaut");
        }
        // l'index unique n'autorise qu'une grille par défaut : on retire d'abord l'ancienne
        templateRepository.findByCompanyIdAndDefaultTemplateTrue(actor.companyId()).ifPresent(old -> old.setDefaultTemplate(false));
        templateRepository.flush();
        t.setDefaultTemplate(true);
        return toResponse(templateRepository.saveAndFlush(t), false);
    }

    /** Grille jamais utilisée : supprimée. Grille utilisée : archivée (les évaluations restent lisibles). */
    @Transactional
    public void remove(Actor actor, Long id) {
        ensureCanEdit(actor);
        EvaluationTemplate t = find(actor, id);
        if (t.isDefaultTemplate()) {
            throw new BusinessException("Choisissez d'abord une autre grille par défaut");
        }
        if (evaluationRepository.existsByTemplateId(t.getId())) {
            t.setArchived(true);
        } else {
            templateRepository.delete(t);
        }
    }

    @Transactional
    public EvaluationTemplateResponse restore(Actor actor, Long id) {
        ensureCanEdit(actor);
        EvaluationTemplate t = find(actor, id);
        if (!t.isArchived()) return toResponse(t, false);
        ensureNameFree(actor.companyId(), t.getName(), t.getId());
        t.setArchived(false);
        return toResponse(templateRepository.saveAndFlush(t), false);
    }

    // =================== Utilisé par les évaluations (7.3) ===================

    /** Grille active de l'entreprise ; à défaut d'identifiant, la grille par défaut. */
    @Transactional
    public EvaluationTemplate activeOrDefault(Actor actor, Long id) {
        ensureStarterTemplate(actor);
        if (id == null) {
            return templateRepository.findByCompanyIdAndDefaultTemplateTrue(actor.companyId())
                    .orElseThrow(() -> new BusinessException("Aucune grille par défaut : choisissez une grille"));
        }
        EvaluationTemplate t = find(actor, id);
        if (t.isArchived()) {
            throw new BusinessException("Cette grille est archivée");
        }
        return t;
    }

    // =================== Outils ===================

    /** Première visite : grille standard avec les critères du cahier des charges. */
    private void ensureStarterTemplate(Actor actor) {
        if (!templateRepository.findByCompanyIdOrderByNameAsc(actor.companyId()).isEmpty()) return;
        EvaluationTemplate t = newTemplate(actor, "Grille standard",
                "Critères proposés par défaut : à adapter à vos postes.", DEFAULT_CRITERIA);
        t.setDefaultTemplate(true);
        templateRepository.saveAndFlush(t);
    }

    private EvaluationTemplate newTemplate(Actor actor, String name, String description, List<CriterionRequest> criteria) {
        EvaluationTemplate t = new EvaluationTemplate();
        t.setCompany(companyRepository.getReferenceById(actor.companyId()));
        t.setName(name);
        t.setDescription(description);
        t.setCreatedBy(userRepository.getReferenceById(actor.userId()));
        addCriteria(t, criteria);
        return t;
    }

    private static void addCriteria(EvaluationTemplate t, List<CriterionRequest> criteria) {
        for (int i = 0; i < criteria.size(); i++) {
            CriterionRequest r = criteria.get(i);
            EvaluationCriterion c = new EvaluationCriterion();
            c.setTemplate(t);
            c.setLabel(r.label().trim());
            c.setDescription(clean(r.description()));
            c.setWeight(r.weight());
            c.setSortOrder(i);
            t.getCriteria().add(c);
        }
    }

    private static boolean sameCriteria(List<EvaluationCriterion> current, List<CriterionRequest> requested) {
        if (current.size() != requested.size()) return false;
        for (int i = 0; i < current.size(); i++) {
            EvaluationCriterion c = current.get(i);
            CriterionRequest r = requested.get(i);
            if (!c.getLabel().equals(r.label().trim())
                    || !Objects.equals(c.getDescription(), clean(r.description()))
                    || c.getWeight() != r.weight()) {
                return false;
            }
        }
        return true;
    }

    private void ensureNameFree(Long companyId, String name, Long exceptId) {
        boolean taken = templateRepository.findByCompanyIdOrderByNameAsc(companyId).stream()
                .anyMatch(t -> !t.isArchived() && t.getName().equalsIgnoreCase(name) && !t.getId().equals(exceptId));
        if (taken) {
            throw new ConflictException("Une grille porte déjà ce nom");
        }
    }

    private static void ensureCanEdit(Actor actor) {
        if (actor.isManager()) {
            throw new ForbiddenActionException("Seuls l'administrateur et les recruteurs peuvent modifier les grilles");
        }
    }

    private EvaluationTemplate find(Actor actor, Long id) {
        return templateRepository.findByIdAndCompanyId(id, actor.companyId())
                .orElseThrow(() -> new ResourceNotFoundException("Grille introuvable"));
    }

    private EvaluationTemplateResponse toResponse(EvaluationTemplate t, boolean newVersion) {
        int total = t.getCriteria().stream().mapToInt(EvaluationCriterion::getWeight).sum();
        List<CriterionResponse> criteria = t.getCriteria().stream()
                .map(c -> new CriterionResponse(c.getId(), c.getLabel(), c.getDescription(), c.getWeight(),
                        total == 0 ? 0 : Math.round(c.getWeight() * 100f / total)))
                .toList();
        return new EvaluationTemplateResponse(t.getId(), t.getName(), t.getDescription(), t.isDefaultTemplate(),
                t.isArchived(), t.getId() != null && evaluationRepository.existsByTemplateId(t.getId()),
                criteria, t.getCreatedAt(), t.getUpdatedAt(), newVersion);
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
