package platform.dto.response;

import java.time.LocalDate;
import java.util.List;

public record ApplicationFormResponse(
        Long jobId, String jobTitle, String companyName, LocalDate deadline,
        boolean alreadyApplied, Long applicationId,
        List<ApplicationQuestionResponse> questions,
        List<DocumentResponse> documents) {}