package platform.dto.request;

import platform.enums.*;

import java.math.BigDecimal;
import java.util.List;

public record PublicJobQuery(
        String q, String city, String country, String sector,
        List<ContractType> contractType,
        List<ExperienceLevel> experienceLevel,
        List<RemotePolicy> remotePolicy,
        BigDecimal salaryMin, String currency,
        Integer postedWithinDays, Long companyId,
        PublicJobSort sort) {}