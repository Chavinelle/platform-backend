package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.InterviewAnswerRequest;
import platform.dto.response.CandidateInterviewView;
import platform.dto.response.MyApplicationDetail;
import platform.dto.response.MyApplicationItem;
import platform.dto.response.PageResponse;
import platform.enums.ApplicationStatus;
import platform.security.CustomUserDetails;
import platform.services.CandidateInterviewService;
import platform.services.MyApplicationService;
import platform.storage.FileResponses;

import java.util.List;

@RestController
@RequestMapping("/api/candidate/applications")
@RequiredArgsConstructor
public class MyApplicationController {

    private final MyApplicationService service;
    private final CandidateInterviewService interviewService;

    @GetMapping
    public PageResponse<MyApplicationItem> list(@AuthenticationPrincipal CustomUserDetails u,
                                                @RequestParam(required = false) ApplicationStatus status,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "10") int size) {
        return service.list(u.getId(), status, page, size);
    }

    @GetMapping("/{id}")
    public MyApplicationDetail get(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return service.get(u.getId(), id);
    }

    @GetMapping("/{id}/documents/{documentId}/download")
    public ResponseEntity<Resource> download(@AuthenticationPrincipal CustomUserDetails u,
                                             @PathVariable Long id, @PathVariable Long documentId) {
        return FileResponses.of(service.downloadDocument(u.getId(), id, documentId), false);
    }

    @PostMapping("/{id}/withdraw")
    public MyApplicationDetail withdraw(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return service.withdraw(u.getId(), id);
    }

    @GetMapping("/{id}/interviews")
    public List<CandidateInterviewView> interviews(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return interviewService.list(u.getId(), id);
    }

    /** Accepter, refuser ou proposer un autre créneau. */
    @PostMapping("/{id}/interviews/{interviewId}/response")
    public CandidateInterviewView respond(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id,
                                          @PathVariable Long interviewId,
                                          @Valid @RequestBody InterviewAnswerRequest request) {
        return interviewService.respond(u.getId(), id, interviewId, request);
    }
}
