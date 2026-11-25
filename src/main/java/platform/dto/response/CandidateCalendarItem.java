package platform.dto.response;

import platform.enums.InterviewStatus;
import platform.enums.InterviewType;

import java.time.LocalDateTime;

/** Entretien affiché dans l'agenda du candidat (sans informations internes). */
public record CandidateCalendarItem(
        Long id,
        Long applicationId,
        String jobTitle,
        String companyName,
        InterviewType type,
        InterviewStatus status,
        LocalDateTime startsAt,
        LocalDateTime endsAt,
        int durationMinutes,
        String location,
        String meetingUrl) {}
