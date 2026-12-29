package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import platform.dto.request.ApplicationFilters;
import platform.dto.request.BulkMoveRequest;
import platform.dto.request.ManualApplicationRequest;
import platform.dto.request.MoveStageRequest;
import platform.dto.request.RatingRequest;
import platform.dto.request.TagsRequest;
import platform.dto.response.BulkMoveResponse;
import platform.dto.response.CandidateMessageResponse;
import platform.dto.response.CompanyApplicationItem;
import platform.dto.response.JobBoardResponse;
import platform.dto.response.ManualApplicationResponse;
import platform.dto.response.PageResponse;
import platform.dto.response.RecruiterApplicationDetail;
import platform.dto.response.RecruiterApplicationItem;
import platform.enums.ApplicationStatus;
import platform.enums.ExportFormat;
import platform.enums.RecruiterApplicationSort;
import platform.security.Actor;
import platform.security.CustomUserDetails;
import platform.services.ApplicationExportService;
import platform.services.ApplicationStageService;
import platform.services.ApplicationTriageService;
import platform.services.CandidateSheetService;
import platform.services.ManualApplicationService;
import platform.services.RecruiterApplicationService;
import platform.storage.FileResponses;

import java.util.List;

@RestController
@RequestMapping("/api/company")
@RequiredArgsConstructor
public class RecruiterApplicationController {

    private final RecruiterApplicationService service;
    private final ApplicationStageService stageService;
    private final ApplicationTriageService triageService;
    private final ApplicationExportService exportService;
    private final ManualApplicationService manualService;
    private final CandidateSheetService sheetService;

    @GetMapping("/jobs/{jobId}/applications")
    public PageResponse<RecruiterApplicationItem> list(@AuthenticationPrincipal CustomUserDetails u,
                                                       @PathVariable Long jobId,
                                                       @RequestParam(required = false) String q,
                                                       @RequestParam(required = false) ApplicationStatus status,
                                                       @RequestParam(required = false) Long stageId,
                                                       @RequestParam(required = false) Boolean knockout,
                                                       @RequestParam(required = false) Integer minRating,
                                                       @RequestParam(required = false) String tag,
                                                       @RequestParam(defaultValue = "RECENT") RecruiterApplicationSort sort,
                                                       @RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return service.list(Actor.of(u), jobId,
                new ApplicationFilters(q, status, stageId, knockout, minRating, tag, sort), page, size);
    }

    /**
     * Ajout manuel d'un candidat (cooptation, candidature papier…).
     * Partie « data » : JSON {@link ManualApplicationRequest} ; partie « cv » : fichier PDF ou DOCX facultatif.
     */
    @PostMapping(value = "/jobs/{jobId}/applications", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ManualApplicationResponse addManual(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long jobId,
                                               @Valid @RequestPart("data") ManualApplicationRequest request,
                                               @RequestPart(value = "cv", required = false) MultipartFile cv) {
        return manualService.add(Actor.of(u), jobId, request, cv);
    }

    /** Déplace (ou rejette) plusieurs candidatures d'une offre en une fois. */
    @PostMapping("/jobs/{jobId}/applications/bulk-move")
    public BulkMoveResponse bulkMove(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long jobId,
                                     @Valid @RequestBody BulkMoveRequest request) {
        return stageService.bulkMove(Actor.of(u), jobId, request);
    }

    /** Modèle du message de rejet groupé (avec les variables {prénom}, {nom}). */
    @GetMapping("/jobs/{jobId}/rejection-message")
    public CandidateMessageResponse rejectionTemplate(@AuthenticationPrincipal CustomUserDetails u,
                                                      @PathVariable Long jobId) {
        return stageService.rejectionTemplate(Actor.of(u), jobId);
    }

    /** Export CSV ou Excel, avec les mêmes filtres que la liste. */
    @GetMapping("/jobs/{jobId}/applications/export")
    public ResponseEntity<Resource> export(@AuthenticationPrincipal CustomUserDetails u,
                                           @PathVariable Long jobId,
                                           @RequestParam(defaultValue = "CSV") ExportFormat format,
                                           @RequestParam(required = false) String q,
                                           @RequestParam(required = false) ApplicationStatus status,
                                           @RequestParam(required = false) Long stageId,
                                           @RequestParam(required = false) Boolean knockout,
                                           @RequestParam(required = false) Integer minRating,
                                           @RequestParam(required = false) String tag,
                                           @RequestParam(defaultValue = "RECENT") RecruiterApplicationSort sort) {
        return FileResponses.of(exportService.export(Actor.of(u), jobId,
                new ApplicationFilters(q, status, stageId, knockout, minRating, tag, sort), format), false);
    }

    @GetMapping("/jobs/{jobId}/board")
    public JobBoardResponse board(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long jobId) {
        return service.board(Actor.of(u), jobId);
    }

    /** Liste « Candidats » : toutes les candidatures de l'entreprise, toutes offres confondues. */
    @GetMapping("/applications")
    public PageResponse<CompanyApplicationItem> listAll(@AuthenticationPrincipal CustomUserDetails u,
                                                        @RequestParam(required = false) String q,
                                                        @RequestParam(required = false) Long jobId,
                                                        @RequestParam(required = false) ApplicationStatus status,
                                                        @RequestParam(defaultValue = "0") int page,
                                                        @RequestParam(defaultValue = "20") int size) {
        return service.listAll(Actor.of(u), q, jobId, status, page, size);
    }

    @GetMapping("/applications/{id}")
    public RecruiterApplicationDetail get(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return service.get(Actor.of(u), id);
    }

    @PutMapping("/applications/{id}/stage")
    public RecruiterApplicationDetail move(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id,
                                           @Valid @RequestBody MoveStageRequest request) {
        return stageService.move(Actor.of(u), id, request);
    }

    /** Rouvre une candidature rejetée : retour à l'étape où elle était avant le rejet (motif obligatoire). */
    @PostMapping("/applications/{id}/reopen")
    public RecruiterApplicationDetail reopen(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id,
                                             @Valid @RequestBody platform.dto.request.ReopenRequest request) {
        return stageService.reopen(Actor.of(u), id, request.reason());
    }

    /** Message de rejet par défaut, à afficher (et modifier) avant de rejeter. */
    @GetMapping("/applications/{id}/rejection-message")
    public CandidateMessageResponse rejectionMessage(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return stageService.rejectionPreview(Actor.of(u), id);
    }

    /** Message d'embauche par défaut, à afficher (et modifier) avant de marquer le candidat comme embauché. */
    @GetMapping("/applications/{id}/hire-message")
    public CandidateMessageResponse hireMessage(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return stageService.hirePreview(Actor.of(u), id);
    }

    @PutMapping("/applications/{id}/rating")
    public RecruiterApplicationDetail rate(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id,
                                           @Valid @RequestBody RatingRequest request) {
        return triageService.rate(Actor.of(u), id, request.rating());
    }

    @PutMapping("/applications/{id}/tags")
    public RecruiterApplicationDetail setTags(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id,
                                              @Valid @RequestBody TagsRequest request) {
        return triageService.setTags(Actor.of(u), id, request.tags());
    }

    /** Étiquettes déjà utilisées dans l'entreprise (suggestions à la saisie). */
    @GetMapping("/application-tags")
    public List<String> tagSuggestions(@AuthenticationPrincipal CustomUserDetails u) {
        return triageService.suggestions(Actor.of(u));
    }

    /** « Fiche candidat » en PDF : candidature et profil complet (utile sans CV). */
    @GetMapping("/applications/{id}/sheet")
    public ResponseEntity<Resource> sheet(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id,
                                          @RequestParam(defaultValue = "false") boolean inline) {
        return FileResponses.of(sheetService.sheet(Actor.of(u), id), inline);
    }

    /** {@code inline=true} : affichage dans l'aperçu intégré au lieu d'un téléchargement. */
    @GetMapping("/applications/{id}/documents/{documentId}/download")
    public ResponseEntity<Resource> download(@AuthenticationPrincipal CustomUserDetails u,
                                             @PathVariable Long id, @PathVariable Long documentId,
                                             @RequestParam(defaultValue = "false") boolean inline) {
        return FileResponses.of(service.downloadDocument(Actor.of(u), id, documentId), inline);
    }
}
