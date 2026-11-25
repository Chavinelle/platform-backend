package platform.dto.response;

import platform.enums.ContractType;
import platform.enums.ExperienceLevel;
import platform.enums.RemotePolicy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record PublicJobDetail(
        Long id, String title, PublicCompanyCard company,
        String description, String missions, String requiredProfile, String benefits,
        ContractType contractType, ExperienceLevel experienceLevel,
        String city, String country, RemotePolicy remotePolicy,
        BigDecimal salaryMin, BigDecimal salaryMax, String salaryCurrency,
        int positionsCount, LocalDate deadline, LocalDateTime publishedAt,
        List<String> skills, int questionsCount) {}