package platform.dto.response;

import platform.enums.CompanyStatus;

public record CompanyProfileResponse(
        Long id,
        String name,
        String sector,
        String size,
        String country,
        String city,
        String website,
        String description,
        String coreValues,
        String linkedinUrl,
        String facebookUrl,
        String xUrl,
        CompanyStatus status,
        boolean hasLogo,
        boolean hasBanner
) {}