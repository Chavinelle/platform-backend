package platform.controllers;

import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.response.RecruitmentStats;
import platform.security.Actor;
import platform.security.CustomUserDetails;
import platform.services.RecruitmentStatsService;
import platform.services.StatsReportService;
import platform.enums.ReportFormat;
import platform.storage.FileResponses;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;

import java.time.LocalDate;

/** Indicateurs de recrutement de l'entreprise (un manager : ses offres assignées). */
@RestController
@RequestMapping("/api/company/stats")
@RequiredArgsConstructor
public class RecruitmentStatsController {

    private final RecruitmentStatsService service;
    private final StatsReportService reports;

    /** {@code from}/{@code to} au format AAAA-MM-JJ (par défaut : les 90 derniers jours) ; {@code jobId} facultatif. */
    @GetMapping
    public RecruitmentStats stats(@AuthenticationPrincipal CustomUserDetails u,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                  @RequestParam(required = false) Long jobId) {
        return service.compute(Actor.of(u), from, to, jobId);
    }

    /** Rapport téléchargeable (Excel ou PDF), avec les mêmes filtres que le tableau de bord. */
    @GetMapping("/export")
    public ResponseEntity<Resource> export(@AuthenticationPrincipal CustomUserDetails u,
                                           @RequestParam(defaultValue = "XLSX") ReportFormat format,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                           @RequestParam(required = false) Long jobId) {
        return FileResponses.of(reports.export(Actor.of(u), from, to, jobId, format), false);
    }
}
