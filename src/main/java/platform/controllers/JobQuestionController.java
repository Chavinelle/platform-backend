package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.SaveQuestionsRequest;
import platform.dto.response.QuestionResponse;
import platform.security.Actor;
import platform.security.CustomUserDetails;
import platform.services.JobQuestionService;

import java.util.List;

@RestController
@RequestMapping("/api/company/jobs/{jobId}/questions")
@RequiredArgsConstructor
public class JobQuestionController {

    private final JobQuestionService service;

    @GetMapping
    public List<QuestionResponse> list(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long jobId) {
        return service.list(Actor.of(u), jobId);
    }

    @PutMapping
    public List<QuestionResponse> replace(@AuthenticationPrincipal CustomUserDetails u,
                                          @PathVariable Long jobId,
                                          @Valid @RequestBody SaveQuestionsRequest request) {
        return service.replace(Actor.of(u), jobId, request.questions());
    }
}