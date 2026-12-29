package platform.dto.response;

import platform.enums.InterviewResponse;
import platform.enums.InterviewStatus;
import platform.enums.InterviewType;

import java.time.LocalDateTime;
import java.util.List;

/** Entretien vu par l'entreprise. */
public record InterviewView(
        Long id,
        Long version,
        Long applicationId,
        InterviewType type,
        InterviewStatus status,
        LocalDateTime startsAt,
        int durationMinutes,
        LocalDateTime endsAt,
        String location,
        String meetingUrl,
        String candidateMessage,
        List<PersonRef> participants,
        InterviewResponse candidateResponse,
        String candidateComment,
        LocalDateTime candidateProposedAt,
        LocalDateTime respondedAt,
        String cancelReason,                 // interne (RG7)
        String createdByName,
        LocalDateTime createdAt,
        /* plus aucun participant actif (départ, désactivation) : les RH peuvent indiquer l'issue à leur place */
        boolean noActiveParticipant) {}
