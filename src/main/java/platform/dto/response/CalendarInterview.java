package platform.dto.response;

import platform.enums.InterviewStatus;
import platform.enums.InterviewType;

import java.time.LocalDateTime;
import java.util.List;

/** Entretien affiché dans l'agenda de l'entreprise. */
public record CalendarInterview(
        Long id,
        Long applicationId,
        String candidateName,
        String jobTitle,
        InterviewType type,
        InterviewStatus status,
        LocalDateTime startsAt,
        LocalDateTime endsAt,
        int durationMinutes,
        String location,
        String meetingUrl,
        List<PersonRef> participants) {}
