package platform.dto.response;

public record PublicCompanyProfile(
        Long id, String name, String sector, String size, String country, String city,
        String website, String description, String coreValues,
        String linkedinUrl, String facebookUrl, String xUrl,
        boolean hasLogo, boolean hasBanner, long activeJobsCount) {}