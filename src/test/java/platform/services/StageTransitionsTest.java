package platform.services;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import platform.entities.Application;
import platform.entities.PipelineStage;
import platform.enums.ApplicationStatus;
import platform.enums.StageKind;
import platform.exception.BusinessException;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Règles de déplacement dans le pipeline : avancer d'une étape, reculer d'une étape, rejeter, rouvrir un rejet. */
class StageTransitionsTest {

    /** Pipeline par défaut : 0 Nouvelle … 6 Proposition, 7 Embauché, 8 Rejeté. */
    private static final String[] NAMES = {"Nouvelle candidature", "Présélection", "Entretien téléphonique", "Test technique",
            "Entretien RH / technique", "Entretien final", "Proposition", "Embauché", "Rejeté / Désisté"};
    private final List<PipelineStage> stages = new ArrayList<>();

    StageTransitionsTest() {
        for (int i = 0; i < NAMES.length; i++) {
            PipelineStage s = new PipelineStage();
            s.setId(100L + i);
            s.setName(NAMES[i]);
            s.setSortOrder(i);
            s.setKind(i == 0 ? StageKind.ENTREE : i == 7 ? StageKind.EMBAUCHE : i == 8 ? StageKind.REJET : StageKind.STANDARD);
            stages.add(s);
        }
    }

    private Application at(int stage, ApplicationStatus status) {
        Application a = new Application();
        a.setStage(stages.get(stage));
        a.setStatus(status);
        return a;
    }

    private Application active(int stage) {
        return at(stage, stage == 0 ? ApplicationStatus.RECUE : ApplicationStatus.EN_COURS);
    }

    @Test
    @DisplayName("Avancer d'une étape : autorisé, sans motif")
    void nextStep() {
        StageTransitions.Move m = StageTransitions.check(active(1), stages, stages.get(2));
        assertThat(m.kind()).isEqualTo(StageTransitions.Kind.NEXT);
        assertThat(m.reasonRequired()).isFalse();
    }

    @Test
    @DisplayName("Sauter une étape : refusé, avec l'étape suivante indiquée")
    void skipRefused() {
        assertThatThrownBy(() -> StageTransitions.check(active(1), stages, stages.get(4)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("une étape à la fois").hasMessageContaining("Entretien téléphonique");
    }

    @Test
    @DisplayName("Embaucher directement depuis « Nouvelle candidature » : refusé")
    void hireFromStartRefused() {
        assertThatThrownBy(() -> StageTransitions.check(active(0), stages, stages.get(7)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("que depuis l'étape « Proposition »");
    }

    @Test
    @DisplayName("Embaucher depuis « Proposition » : autorisé")
    void hireFromOffer() {
        assertThat(StageTransitions.check(active(6), stages, stages.get(7)).kind()).isEqualTo(StageTransitions.Kind.NEXT);
    }

    @Test
    @DisplayName("Rejeter depuis n'importe quelle étape active : autorisé, motif obligatoire")
    void rejectAnywhere() {
        for (int i = 0; i <= 6; i++) {
            StageTransitions.Move m = StageTransitions.check(active(i), stages, stages.get(8));
            assertThat(m.kind()).isEqualTo(StageTransitions.Kind.REJECT);
            assertThat(m.reasonRequired()).isTrue();
        }
    }

    @Test
    @DisplayName("Reculer d'une étape : autorisé, motif obligatoire")
    void backOneStep() {
        StageTransitions.Move m = StageTransitions.check(active(3), stages, stages.get(2));
        assertThat(m.kind()).isEqualTo(StageTransitions.Kind.BACK);
        assertThat(m.reasonRequired()).isTrue();
    }

    @Test
    @DisplayName("Reculer de plusieurs étapes : refusé")
    void backSeveralRefused() {
        assertThatThrownBy(() -> StageTransitions.check(active(4), stages, stages.get(1)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("que d'une étape");
    }

    @Test
    @DisplayName("Embauche définitive : aucun déplacement, pas même un rejet")
    void hiredIsFinal() {
        Application hired = at(7, ApplicationStatus.EMBAUCHEE);
        assertThatThrownBy(() -> StageTransitions.check(hired, stages, stages.get(6))).hasMessageContaining("définitive");
        assertThatThrownBy(() -> StageTransitions.check(hired, stages, stages.get(8))).hasMessageContaining("définitive");
    }

    @Test
    @DisplayName("Candidature rejetée : on ne la déplace pas, on la rouvre")
    void rejectedNeedsReopen() {
        assertThatThrownBy(() -> StageTransitions.check(at(8, ApplicationStatus.REJETEE), stages, stages.get(2)))
                .hasMessageContaining("Rouvrir");
    }

    @Test
    @DisplayName("Candidature retirée : aucun déplacement")
    void withdrawnFrozen() {
        assertThatThrownBy(() -> StageTransitions.check(at(8, ApplicationStatus.RETIREE), stages, stages.get(2)))
                .hasMessageContaining("retiré");
    }

    @Test
    @DisplayName("Rouvrir : retour à l'étape d'avant le rejet ; à défaut, l'étape d'entrée")
    void reopenTarget() {
        Application rejected = at(8, ApplicationStatus.REJETEE);
        assertThat(StageTransitions.reopenTarget(rejected, stages, "Test technique").getName()).isEqualTo("Test technique");
        assertThat(StageTransitions.reopenTarget(rejected, stages, null).getName()).isEqualTo("Nouvelle candidature");
        assertThat(StageTransitions.reopenTarget(rejected, stages, "Étape supprimée").getName()).isEqualTo("Nouvelle candidature");
    }

    @Test
    @DisplayName("Rouvrir une candidature qui n'est pas rejetée : refusé")
    void reopenOnlyRejected() {
        assertThatThrownBy(() -> StageTransitions.reopenTarget(active(2), stages, "Présélection"))
                .hasMessageContaining("Seule une candidature rejetée");
    }
}
