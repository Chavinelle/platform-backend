package platform.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Décision de modération sur une offre : CLASSER (signalements sans suite), RETIRER (motif obligatoire,
 * communiqué à l'entreprise) ou RETABLIR (lever un retrait).
 */
public record ModerationRequest(
        @NotNull(message = "Choisissez une action") Action action,
        @Size(max = 1000, message = "Motif trop long (1000 caractères maximum)") String reason) {

    public enum Action { CLASSER, RETIRER, RETABLIR }
}
