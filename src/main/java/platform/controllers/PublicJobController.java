package platform.controllers;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.PublicJobQuery;
import platform.dto.response.PageResponse;
import platform.dto.response.PublicFiltersResponse;
import platform.dto.response.PublicJobDetail;
import platform.dto.response.PublicJobSummary;
import platform.enums.*;
import platform.security.CustomUserDetails;
import platform.services.JobViewService;
import platform.services.PublicJobService;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/public/jobs")
@RequiredArgsConstructor
public class PublicJobController {

    private final PublicJobService service;
    private final JobViewService viewService;

    @GetMapping
    public PageResponse<PublicJobSummary> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String country,
            @RequestParam(required = false) String sector,
            @RequestParam(required = false) List<ContractType> contractType,
            @RequestParam(required = false) List<ExperienceLevel> experienceLevel,
            @RequestParam(required = false) List<RemotePolicy> remotePolicy,
            @RequestParam(required = false) BigDecimal salaryMin,
            @RequestParam(required = false) String currency,
            @RequestParam(required = false) Integer postedWithinDays,
            @RequestParam(required = false) Long companyId,
            @RequestParam(defaultValue = "RECENT") PublicJobSort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {

        PublicJobQuery query = new PublicJobQuery(q, city, country, sector, contractType, experienceLevel,
                remotePolicy, salaryMin, currency, postedWithinDays, companyId, sort);
        return service.search(query, page, size);
    }

    @GetMapping("/filters")
    public PublicFiltersResponse filters() {
        return service.filters();
    }

    @GetMapping("/{id}")
    public PublicJobDetail get(@PathVariable Long id,
                               @AuthenticationPrincipal CustomUserDetails viewer,
                               HttpServletRequest request) {
        PublicJobDetail detail = service.get(id);
        viewService.record(id, detail.company().id(), viewer, request);
        return detail;
    }
}