package platform.controllers;

import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import platform.dto.response.CalendarInterview;
import platform.dto.response.CandidateCalendarItem;
import platform.dto.response.PersonRef;
import platform.security.Actor;
import platform.security.CustomUserDetails;
import platform.services.InterviewCalendarService;

import java.time.LocalDateTime;
import java.util.List;

/** Agenda des entretiens : {@code from} et {@code to} au format ISO (2026-11-23T00:00:00), heure locale. */
@RestController
@RequiredArgsConstructor
public class InterviewCalendarController {

    private final InterviewCalendarService service;

    /** {@code memberId} absent : toute l'entreprise (ignoré pour un manager, qui ne voit que ses entretiens). */
    @GetMapping("/api/company/interviews")
    public List<CalendarInterview> company(@AuthenticationPrincipal CustomUserDetails u,
                                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
                                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
                                           @RequestParam(required = false) Long memberId) {
        return service.forCompany(Actor.of(u), from, to, memberId);
    }

    @GetMapping("/api/company/interviews/members")
    public List<PersonRef> members(@AuthenticationPrincipal CustomUserDetails u) {
        return service.members(Actor.of(u));
    }

    @GetMapping("/api/candidate/interviews")
    public List<CandidateCalendarItem> candidate(@AuthenticationPrincipal CustomUserDetails u,
                                                 @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
                                                 @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        return service.forCandidate(u.getId(), from, to);
    }
}
