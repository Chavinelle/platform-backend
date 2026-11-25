package platform.dto.response;

import platform.enums.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record PublicJobSummary(
        Long id, String title,
        Long companyId, String companyName, String companySector, boolean companyHasLogo,
        String city, String country,
        ContractType contractType, ExperienceLevel experienceLevel, RemotePolicy remotePolicy,
        BigDecimal salaryMin, BigDecimal salaryMax, String salaryCurrency,
        LocalDate deadline, LocalDateTime publishedAt,
        List<String> skills, String excerpt) {}