package platform.dto.response;

import platform.enums.ContractType;
import platform.enums.ProfileVisibility;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ProfileResponse(
        Long id,
        String firstName,
        String lastName,
        String email,
        String phone,
        String city,
        String country,
        String headline,
        String summary,
        LocalDate birthDate,
        String linkedinUrl,
        String githubUrl,
        String portfolioUrl,
        ContractType desiredContractType,
        String desiredLocation,
        boolean mobile,
        BigDecimal expectedSalary,
        ProfileVisibility visibility,
        boolean hasPhoto
) {}