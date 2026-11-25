package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.SavePipelineRequest;
import platform.dto.response.StageResponse;
import platform.security.Actor;
import platform.security.CustomUserDetails;
import platform.services.PipelineService;

import java.util.List;

@RestController
@RequestMapping("/api/company")
@RequiredArgsConstructor
public class PipelineController {

    private final PipelineService service;

    @GetMapping("/pipeline")
    public List<StageResponse> getCompanyPipeline(@AuthenticationPrincipal CustomUserDetails u) {
        return service.getCompanyPipeline(Actor.of(u));
    }

    @PutMapping("/pipeline")
    public List<StageResponse> replaceCompanyPipeline(@AuthenticationPrincipal CustomUserDetails u,
                                                      @Valid @RequestBody SavePipelineRequest request) {
        return service.replaceCompanyPipeline(Actor.of(u), request.stages());
    }

    @GetMapping("/jobs/{jobId}/pipeline")
    public List<StageResponse> getJobPipeline(@AuthenticationPrincipal CustomUserDetails u,
                                              @PathVariable Long jobId) {
        return service.getJobPipeline(Actor.of(u), jobId);
    }

    @PutMapping("/jobs/{jobId}/pipeline")
    public List<StageResponse> replaceJobPipeline(@AuthenticationPrincipal CustomUserDetails u,
                                                  @PathVariable Long jobId,
                                                  @Valid @RequestBody SavePipelineRequest request) {
        return service.replaceJobPipeline(Actor.of(u), jobId, request.stages());
    }
}