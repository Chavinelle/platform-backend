package platform.services;

import platform.enums.AuditAction;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.request.ReferentialMergeRequest;
import platform.dto.response.ReferentialView;
import platform.entities.Job;
import platform.entities.ReferentialItem;
import platform.enums.ReferentialKind;
import platform.exception.BusinessException;
import platform.exception.ConflictException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.ReferentialDataRepository;
import platform.repositories.ReferentialItemRepository;

import java.util.*;

/**
 * Référentiels de la plateforme (10.4) : secteurs, compétences, villes.
 * <ul>
 *   <li>Les formulaires proposent les entrées actives ; la saisie libre reste possible.</li>
 *   <li>Ajouter, renommer ou fusionner normalise les données : toutes les orthographes d'une valeur
 *       (casse et espaces ignorés) prennent le libellé choisi, sans créer de doublon (ex. une compétence
 *       présente deux fois sur un même profil).</li>
 *   <li>Archiver une entrée la retire des suggestions sans toucher aux données.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class ReferentialService {

    static final int MAX_FREE_VALUES = 50;
    static final int MAX_SUGGESTIONS = 1000;

    private final ReferentialItemRepository itemRepository;
    private final AuditService audit;
    private final ReferentialDataRepository data;

    // =================== Suggestions (public) ===================

    @Transactional(readOnly = true)
    public List<String> suggestions(ReferentialKind kind) {
        return itemRepository.findByKindAndArchivedFalseOrderByLabelAsc(kind).stream()
                .map(ReferentialItem::getLabel).limit(MAX_SUGGESTIONS).toList();
    }

    // =================== Gestion (super administrateur) ===================

    @Transactional(readOnly = true)
    public ReferentialView view(ReferentialKind kind) {
        Map<String, Usage> usage = usage(kind);
        List<ReferentialItem> items = itemRepository.findByKindOrderByLabelAsc(kind);
        Set<String> listed = new HashSet<>();
        List<ReferentialView.Item> views = items.stream().map(i -> {
            String key = key(i.getLabel());
            listed.add(key);
            Usage u = usage.get(key);
            return new ReferentialView.Item(i.getId(), i.getLabel(), i.isArchived(), u == null ? 0 : u.count);
        }).toList();
        List<ReferentialView.FreeValue> free = usage.entrySet().stream()
                .filter(e -> !listed.contains(e.getKey()))
                .sorted(Comparator.comparingLong((Map.Entry<String, Usage> e) -> e.getValue().count).reversed()
                        .thenComparing(Map.Entry::getKey))
                .limit(MAX_FREE_VALUES)
                .map(e -> new ReferentialView.FreeValue(e.getValue().sample(), e.getValue().count, e.getValue().variants.size()))
                .toList();
        return new ReferentialView(views, free);
    }

    /** Ajoute une entrée ; les orthographes voisines déjà saisies prennent ce libellé. */
    @Transactional
    public ReferentialView create(ReferentialKind kind, String rawLabel) {
        String label = clean(rawLabel);
        if (itemRepository.findByKindAndLabelIgnoreCase(kind, label).isPresent()) {
            throw new ConflictException("« " + label + " » existe déjà dans ce référentiel");
        }
        ReferentialItem item = new ReferentialItem();
        item.setKind(kind);
        item.setLabel(label);
        itemRepository.save(item);
        normalize(kind, key(label), label);
        audit.record(AuditAction.REFERENTIEL, "REFERENTIAL", item.getId(), null, kind + " : ajout de « " + label + " »");
        return view(kind);
    }

    /** Renomme une entrée ; les données suivent (toutes les orthographes de l'ancien libellé). */
    @Transactional
    public ReferentialView rename(ReferentialKind kind, Long id, String rawLabel) {
        ReferentialItem item = find(kind, id);
        String label = clean(rawLabel);
        itemRepository.findByKindAndLabelIgnoreCase(kind, label)
                .filter(other -> !other.getId().equals(id))
                .ifPresent(other -> {
                    throw new ConflictException("« " + other.getLabel() + " » existe déjà : fusionnez plutôt les deux entrées");
                });
        String oldKey = key(item.getLabel());
        audit.record(AuditAction.REFERENTIEL, "REFERENTIAL", id, null, kind + " : « " + item.getLabel() + " » renommé en « " + label + " »");
        item.setLabel(label);
        itemRepository.flush();
        normalize(kind, oldKey, label);
        if (!oldKey.equals(key(label))) normalize(kind, key(label), label);
        return view(kind);
    }

    @Transactional
    public ReferentialView setArchived(ReferentialKind kind, Long id, boolean archived) {
        ReferentialItem item = find(kind, id);
        item.setArchived(archived);
        audit.record(AuditAction.REFERENTIEL, "REFERENTIAL", id, null, kind + " : « " + item.getLabel() + " » " + (archived ? "archivé" : "réactivé"));
        return view(kind);
    }

    /**
     * Fusion : toutes les orthographes de {@code value} prennent le libellé de l'entrée cible.
     * Si {@code value} est elle-même une entrée du référentiel, cette entrée est supprimée.
     */
    @Transactional
    public ReferentialView merge(ReferentialKind kind, ReferentialMergeRequest req) {
        ReferentialItem target = find(kind, req.targetId());
        String src = key(req.value());
        if (src.equals(key(target.getLabel()))) {
            normalize(kind, src, target.getLabel());           // simple harmonisation de la casse
            return view(kind);
        }
        audit.record(AuditAction.REFERENTIEL, "REFERENTIAL", target.getId(), null,
                kind + " : « " + req.value().trim() + " » fusionné dans « " + target.getLabel() + " »");
        itemRepository.findByKindAndLabelIgnoreCase(kind, req.value().trim()).ifPresent(itemRepository::delete);
        itemRepository.flush();
        normalize(kind, src, target.getLabel());
        return view(kind);
    }

    // =================== Données ===================

    /** Toute valeur dont la clé vaut {@code src} devient {@code target}. */
    private void normalize(ReferentialKind kind, String src, String target) {
        switch (kind) {
            case SECTEUR -> data.renameSector(src, target);
            case VILLE -> {
                data.renameCompanyCity(src, target);
                data.renameJobCity(src, target);
                data.renameCandidateCity(src, target);
                data.renameAlertCity(src, target);
            }
            case COMPETENCE -> {
                data.deleteDuplicateCandidateSkills(src, target);
                data.renameCandidateSkill(src, target);
                for (Job job : data.jobsWithSkill(src)) {
                    // un ensemble : une offre qui avait déjà la compétence cible ne la garde qu'une fois
                    LinkedHashSet<String> skills = new LinkedHashSet<>();
                    for (String s : job.getSkills()) skills.add(key(s).equals(src) ? target : s);
                    job.getSkills().clear();
                    job.getSkills().addAll(skills);
                }
            }
        }
    }

    private static final class Usage {
        long count;
        /** Orthographes (sans espaces autour) et leur nombre d'utilisations. */
        final Map<String, Long> variants = new HashMap<>();

        /** L'orthographe la plus utilisée, proposée comme libellé. */
        String sample() {
            return variants.entrySet().stream()
                    .max(Map.Entry.<String, Long>comparingByValue().thenComparing(Map.Entry.comparingByKey(Comparator.reverseOrder())))
                    .map(Map.Entry::getKey).orElse("");
        }
    }

    /** Utilisation de chaque clé dans les données, toutes sources confondues. */
    private Map<String, Usage> usage(ReferentialKind kind) {
        List<List<Object[]>> sources = switch (kind) {
            case SECTEUR -> List.of(data.sectors());
            case COMPETENCE -> List.of(data.candidateSkills(), data.jobSkills());
            case VILLE -> List.of(data.companyCities(), data.jobCities(), data.candidateCities(), data.alertCities());
        };
        Map<String, Usage> usage = new HashMap<>();
        for (List<Object[]> rows : sources) {
            for (Object[] r : rows) {
                String value = ((String) r[0]).trim();
                long n = (Long) r[1];
                Usage u = usage.computeIfAbsent(key(value), k -> new Usage());
                u.variants.merge(value, n, Long::sum);
                u.count += n;
            }
        }
        return usage;
    }

    // =================== Outils ===================

    private ReferentialItem find(ReferentialKind kind, Long id) {
        return itemRepository.findByIdAndKind(id, kind).orElseThrow(() -> new ResourceNotFoundException("Entrée introuvable"));
    }

    static String key(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private static String clean(String raw) {
        String label = raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
        if (label.isEmpty()) throw new BusinessException("Le libellé est obligatoire");
        if (label.length() > 100) throw new BusinessException("Libellé trop long (100 caractères maximum)");
        return label;
    }
}
