package platform.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import platform.enums.InterviewType;

import java.time.LocalDateTime;
import java.util.List;

/** Report d'un entretien : nouveau créneau et, si besoin, nouveaux lieu et participants. */
public record InterviewRescheduleRequest(
        @NotNull(message = "Version manquante") Long version,
        @NotNull(message = "Choisissez le type d'entretien") InterviewType type,
        @NotNull(message = "Indiquez la date et l'heure") LocalDateTime startsAt,
        @NotNull(message = "Indiquez la durée")
        @Min(value = 15, message = "Durée minimale : 15 minutes")
        @Max(value = 480, message = "Durée maximale : 8 heures") Integer durationMinutes,
        @Size(max = 255, message = "Lieu trop long (255 caractères maximum)") String location,
        @Size(max = 500, message = "Lien trop long (500 caractères maximum)") String meetingUrl,
        @Size(max = 2000, message = "Consignes trop longues (2000 caractères maximum)") String candidateMessage,
        @NotEmpty(message = "Ajoutez au moins un participant")
        @Size(max = 10, message = "10 participants maximum") List<Long> participantIds) {

    /** Mêmes règles de lieu et de participants qu'à la création. */
    public InterviewRequest asRequest() {
        return new InterviewRequest(type, startsAt, durationMinutes, location, meetingUrl, candidateMessage, participantIds);
    }
}
