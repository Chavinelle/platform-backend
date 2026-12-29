package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.CompanyDecisionRequest;
import platform.dto.request.ModerationRequest;
import platform.dto.response.JobReportGroup;
import platform.services.ModerationService;
import java.util.List;
import platform.dto.request.UserStatusRequest;
import platform.dto.response.AdminCompanyDetail;
import platform.dto.response.AdminCompanyItem;
import platform.dto.response.AdminUserItem;
import platform.dto.response.PageResponse;
import platform.enums.CompanyStatus;
import platform.enums.UserStatus;
import platform.security.CustomUserDetails;
import platform.services.AdminCompanyService;
import platform.services.AdminUserService;

/** Espace super administrateur (accès réservé au rôle SUPER_ADMIN par la configuration de sécurité). */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminCompanyService companies;
    private final AdminUserService users;
    private final platform.services.AccountErasureService erasure;
    private final ModerationService moderation;
    private final platform.services.AuditQueryService auditLog;
    private final platform.services.PlatformStatsService platformStats;

    @GetMapping("/companies")
    public PageResponse<AdminCompanyItem> companies(@RequestParam(required = false) String q,
                                                    @RequestParam(required = false) CompanyStatus status,
                                                    @RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "20") int size) {
        return companies.list(q, status, page, size);
    }

    @GetMapping("/companies/{id}")
    public AdminCompanyDetail company(@PathVariable Long id) {
        return companies.get(id);
    }

    /** Validation, refus (motif obligatoire), suspension (motif obligatoire) ou levée de suspension. */
    @PutMapping("/companies/{id}/status")
    public AdminCompanyDetail decide(@PathVariable Long id, @Valid @RequestBody CompanyDecisionRequest request) {
        return companies.decide(id, request);
    }

    @GetMapping("/users")
    public PageResponse<AdminUserItem> users(@RequestParam(required = false) String q,
                                             @RequestParam(required = false) String role,
                                             @RequestParam(required = false) UserStatus status,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        return users.list(q, role, status, page, size);
    }

    @PutMapping("/users/{id}/status")
    public AdminUserItem changeUserStatus(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id,
                                          @Valid @RequestBody UserStatusRequest request) {
        return users.changeStatus(u.getId(), id, request);
    }

    /** Droit à l'effacement d'un candidat, sur demande reçue hors plateforme (11.8) : définitif. */
    @PostMapping("/users/{id}/erase")
    public AdminUserItem eraseUser(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id,
                                   @Valid @RequestBody platform.dto.request.AdminEraseRequest request) {
        return erasure.eraseByAdmin(u.getId(), id, request.reason());
    }

    /** Signalements regroupés par offre ({@code open=true} : seulement ceux à traiter). */
    @GetMapping("/reports")
    public List<JobReportGroup> reports(@RequestParam(defaultValue = "true") boolean open) {
        return moderation.list(open);
    }

    /** Classer les signalements, retirer l'offre (motif obligatoire) ou lever le retrait. */
    @PutMapping("/jobs/{jobId}/moderation")
    public JobReportGroup moderate(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long jobId,
                                   @Valid @RequestBody ModerationRequest request) {
        return moderation.moderate(u.getId(), jobId, request);
    }

    /** Statistiques globales de la plateforme (M11) : 90 derniers jours par défaut, 366 jours au maximum. */
    @GetMapping("/stats")
    public platform.dto.response.PlatformStats stats(
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate from,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate to) {
        return platformStats.compute(from, to);
    }

    /** Journal d'audit, du plus récent au plus ancien ; {@code actor} : recherche dans l'e-mail de l'auteur. */
    @GetMapping("/audit")
    public PageResponse<platform.dto.response.AuditEntryView> audit(
            @RequestParam(required = false) platform.enums.AuditAction action,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate from,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return auditLog.list(action, actor, companyId, from, to, page, size);
    }
}
