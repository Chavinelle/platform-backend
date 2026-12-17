package platform.services;

import platform.entities.Application;
import platform.entities.PipelineStage;
import platform.enums.ApplicationStatus;
import platform.enums.StageKind;
import platform.exception.BusinessException;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Règles de déplacement dans le pipeline (règles de gestion de l'entreprise, validées avec la cliente) :
 * <ul>
 *   <li><b>Avancer</b> : d'une seule étape à la fois. « Embauché » n'est donc accessible que depuis l'étape qui le précède.</li>
 *   <li><b>Rejeter</b> : depuis n'importe quelle étape active (motif obligatoire, RG6).</li>
 *   <li><b>Reculer</b> : d'une seule étape, pour corriger une erreur (motif obligatoire). Jamais depuis « Embauché ».</li>
 *   <li><b>Rouvrir</b> un rejet : retour à l'étape où la candidature était avant le rejet (motif obligatoire, route dédiée).</li>
 *   <li>Une embauche est définitive ; une candidature retirée par le candidat ne bouge plus.</li>
 * </ul>
 * Le pipeline garantit l'ordre : étape d'entrée en premier, « Embauché » en avant-dernier, « Rejeté » en dernier.
 * Classe sans état ni base de données : testée seule (StageTransitionsTest).
 */
public final class StageTransitions {

    /** Nature d'un déplacement autorisé. */
    public enum Kind { NEXT, BACK, REJECT, REOPEN }

    /** Déplacement autorisé, et s'il exige un motif. */
    public record Move(Kind kind, boolean reasonRequired) {}

    private StageTransitions() {}

    /**
     * Vérifie un déplacement (hors réouverture d'un rejet, qui a sa propre route).
     * @param stages toutes les étapes de l'offre
     * @return la nature du déplacement ; sinon BusinessException avec la raison du refus
     */
    public static Move check(Application a, List<PipelineStage> stages, PipelineStage to) {
        if (a.getStatus() == ApplicationStatus.RETIREE) {
            throw new BusinessException("Le candidat a retiré sa candidature : elle ne peut plus être déplacée");
        }
        PipelineStage from = a.getStage();
        if (from != null && Objects.equals(from.getId(), to.getId())) {
            throw new BusinessException("La candidature est déjà à l'étape « " + to.getName() + " »");
        }
        if (a.getStatus() == ApplicationStatus.EMBAUCHEE || (from != null && from.getKind() == StageKind.EMBAUCHE)) {
            throw new BusinessException("Une embauche est définitive : la candidature ne peut plus être déplacée");
        }
        if (a.getStatus() == ApplicationStatus.REJETEE || (from != null && from.getKind() == StageKind.REJET)) {
            throw new BusinessException("Cette candidature est rejetée : utilisez « Rouvrir la candidature » pour la remettre dans le processus");
        }
        if (to.getKind() == StageKind.REJET) {
            return new Move(Kind.REJECT, true);
        }

        List<PipelineStage> line = line(stages);
        int i = indexOf(line, from);
        int j = indexOf(line, to);
        if (j == i + 1) {
            return new Move(Kind.NEXT, false);
        }
        if (j == i - 1) {
            return new Move(Kind.BACK, true);
        }
        String current = from == null ? "?" : from.getName();
        if (to.getKind() == StageKind.EMBAUCHE) {
            String before = line.size() >= 2 ? line.get(line.size() - 2).getName() : "?";
            throw new BusinessException("« " + to.getName() + " » n'est possible que depuis l'étape « " + before
                    + " ». La candidature est à l'étape « " + current + " ».");
        }
        if (j > i) {
            throw new BusinessException("On avance d'une étape à la fois : depuis « " + current + " », l'étape suivante est « "
                    + line.get(i + 1).getName() + " »");
        }
        throw new BusinessException("On ne revient en arrière que d'une étape : depuis « " + current + " », l'étape précédente est « "
                + line.get(i - 1).getName() + " »");
    }

    /**
     * Étape où rouvrir une candidature rejetée : celle où elle était avant le rejet
     * (nom relevé dans l'historique), à défaut l'étape d'entrée.
     */
    public static PipelineStage reopenTarget(Application a, List<PipelineStage> stages, String stageNameBeforeRejection) {
        if (a.getStatus() != ApplicationStatus.REJETEE) {
            throw new BusinessException("Seule une candidature rejetée peut être rouverte");
        }
        List<PipelineStage> line = line(stages);
        return line.stream()
                .filter(s -> s.getKind() != StageKind.EMBAUCHE && s.getName().equalsIgnoreCase(Objects.toString(stageNameBeforeRejection, "")))
                .findFirst()
                .orElse(line.get(0));
    }

    /** Étapes du parcours, dans l'ordre, sans l'étape de rejet. */
    static List<PipelineStage> line(List<PipelineStage> stages) {
        return stages.stream()
                .filter(s -> s.getKind() != StageKind.REJET)
                .sorted(Comparator.comparingInt(PipelineStage::getSortOrder))
                .toList();
    }

    private static int indexOf(List<PipelineStage> line, PipelineStage stage) {
        if (stage == null) return 0;
        for (int k = 0; k < line.size(); k++) {
            if (Objects.equals(line.get(k).getId(), stage.getId())) return k;
        }
        return 0;
    }
}
