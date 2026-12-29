package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.ChangeStatusRequest;
import platform.dto.request.JobRequest;
import platform.dto.response.JobDetailResponse;
import platform.dto.response.JobSummaryResponse;
import platform.dto.response.PageResponse;
import platform.enums.JobStatus;
import platform.security.Actor;
import platform.security.CustomUserDetails;
import platform.services.JobDuplicationService;
import platform.services.JobService;

@RestController
@RequestMapping("/api/company/jobs")
@RequiredArgsConstructor
public class JobController {

    private final JobService jobService;
    private final JobDuplicationService duplicationService;

    @GetMapping
    public PageResponse<JobSummaryResponse> search(@AuthenticationPrincipal CustomUserDetails u,
                                                   @RequestParam(required = false) JobStatus status,
                                                   @RequestParam(required = false) String q,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50),
                Sort.by(Sort.Direction.DESC, "updatedAt"));
        return jobService.search(Actor.of(u), status, q, pageable);
    }

    @GetMapping("/{id}")
    public JobDetailResponse get(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return jobService.get(Actor.of(u), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JobDetailResponse create(@AuthenticationPrincipal CustomUserDetails u,
                                    @Valid @RequestBody JobRequest request) {
        return jobService.create(Actor.of(u), request);
    }

    @PutMapping("/{id}")
    public JobDetailResponse update(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id,
                                    @Valid @RequestBody JobRequest request) {
        return jobService.update(Actor.of(u), id, request);
    }

    @PutMapping("/{id}/status")
    public JobDetailResponse changeStatus(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id,
                                          @Valid @RequestBody ChangeStatusRequest request) {
        return jobService.changeStatus(Actor.of(u), id, request.status());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        jobService.delete(Actor.of(u), id);
    }

    /** Suivre l'offre : recevoir ses notifications. */
    @PutMapping("/{id}/follow")
    public JobDetailResponse follow(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return jobService.follow(Actor.of(u), id, true);
    }

    @DeleteMapping("/{id}/follow")
    public JobDetailResponse unfollow(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return jobService.follow(Actor.of(u), id, false);
    }

    @PostMapping("/{id}/duplicate")
    @ResponseStatus(HttpStatus.CREATED)
    public JobDetailResponse duplicate(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return duplicationService.duplicate(Actor.of(u), id);
    }
}