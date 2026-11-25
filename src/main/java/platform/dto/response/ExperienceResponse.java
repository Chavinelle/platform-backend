package platform.dto.response;

import java.time.LocalDate;

public record ExperienceResponse(Long id, String jobTitle, String companyName, String location,
                                 LocalDate startDate, LocalDate endDate, boolean currentJob,
                                 String description) {}