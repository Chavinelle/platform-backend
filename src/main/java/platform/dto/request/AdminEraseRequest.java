package platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Effacement par le super administrateur (11.8). Le motif est inscrit au journal d'audit :
 * une référence de la demande (date, canal), jamais de donnée personnelle.
 */
public record AdminEraseRequest(
        @NotBlank(message = "Indiquez la référence de la demande (date, canal)")
        @Size(max = 300, message = "Motif trop long (300 caractères maximum)") String reason) {}
