package platform.dto.response;

import platform.enums.CompanyStatus;

import java.time.LocalDateTime;

/** Entreprise vue par le super administrateur ; {@code adminName}/{@code adminEmail} : premier administrateur. */
public record AdminCompanyItem(
        Long id, String name, String sector, String country, String city, CompanyStatus status,
        String statusReason, LocalDateTime statusChangedAt, LocalDateTime createdAt,
        String adminName, String adminEmail, long members, long jobs) {}
