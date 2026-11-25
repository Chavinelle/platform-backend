package platform.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** {@code rating = null} : retire la note. */
public record RatingRequest(
        @Min(value = 1, message = "La note va de 1 à 5") @Max(value = 5, message = "La note va de 1 à 5") Integer rating) {}
