package platform.dto.response;

import platform.enums.ContractType;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record SavedJobItem(
        Long jobId, String title,
        Long companyId, String companyName, boolean companyHasLogo,
        String city, String country, ContractType contractType,
        LocalDate deadline, LocalDateTime savedAt,
        boolean available, boolean applied) {}