package platform.dto.response;

public record PublicCompanyCard(Long id, String name, String sector, String size,
                                String country, String city, boolean hasLogo) {}