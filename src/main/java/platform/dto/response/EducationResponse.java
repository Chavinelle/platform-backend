package platform.dto.response;

import java.time.LocalDate;

public record EducationResponse(Long id, String degree, String institution, String fieldOfStudy,
                                LocalDate startDate, LocalDate endDate, String description) {}