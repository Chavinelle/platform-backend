package platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Remplace dans les données toutes les orthographes de {@code value} par le libellé de l'entrée {@code targetId}. */
public record ReferentialMergeRequest(
        @NotBlank(message = "Indiquez la valeur à fusionner") @Size(max = 100) String value,
        @NotNull(message = "Choisissez l'entrée cible") Long targetId) {}
