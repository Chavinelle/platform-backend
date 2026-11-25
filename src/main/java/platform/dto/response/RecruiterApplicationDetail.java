package platform.dto.response;

import platform.enums.ApplicationSource;
import platform.enums.ApplicationStatus;

import java.time.LocalDateTime;
import java.util.List;

public record RecruiterApplicationDetail(
        Long id, Long jobId, String jobTitle,
        ApplicationStatus status, Long stageId, String stageName, String stageColor,
        ApplicationSource source, boolean knockoutFlagged,
        Integer rating, List<String> tags,
        LocalDateTime appliedAt, LocalDateTime updatedAt, LocalDateTime withdrawnAt,
        CandidateSnapshot candidate,
        String coverLetter,
        List<RecruiterAnswerView> answers,
        List<ApplicationDocumentView> documents,
        List<RecruiterHistoryEntry> history,
        boolean canManage) {}
