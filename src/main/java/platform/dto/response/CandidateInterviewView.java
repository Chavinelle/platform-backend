package platform.dto.response;

import platform.enums.InterviewResponse;
import platform.enums.InterviewStatus;
import platform.enums.InterviewType;

import java.time.LocalDateTime;

/** Entretien vu par le candidat : ni participants, ni motif d'annulation interne (RG7). */
public record CandidateInterviewView(
        Long id,
        Long version,
        InterviewType type,
        InterviewStatus status,
        LocalDateTime startsAt,
        int durationMinutes,
        LocalDateTime endsAt,
        String location,
        String meetingUrl,
        String candidateMessage,
        InterviewResponse candidateResponse,
        String candidateComment,
        LocalDateTime candidateProposedAt,
        LocalDateTime respondedAt,
        boolean canRespond) {}
