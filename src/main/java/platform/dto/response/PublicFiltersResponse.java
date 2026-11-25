package platform.dto.response;

import java.util.List;

public record PublicFiltersResponse(List<String> sectors, List<String> countries) {}