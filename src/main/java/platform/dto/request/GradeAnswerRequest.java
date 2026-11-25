package platform.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Note d'une question ouverte ou d'un exercice de code ; le maximum est vérifié par le service. */
public record GradeAnswerRequest(
        @NotNull(message = "Indiquez les points attribués")
        @DecimalMin(value = "0", message = "Les points ne peuvent pas être négatifs")
        @Digits(integer = 3, fraction = 2, message = "Deux décimales maximum") BigDecimal points,
        @Size(max = 2000, message = "Commentaire trop long (2000 caractères maximum)") String comment) {}
