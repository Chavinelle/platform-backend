package platform.services;

import platform.enums.AuditAction;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.request.ApplicationFilters;
import platform.entities.Application;
import platform.entities.CandidateProfile;
import platform.entities.Job;
import platform.enums.ApplicationSource;
import platform.enums.ApplicationStatus;
import platform.enums.ExportFormat;
import platform.exception.BusinessException;
import platform.repositories.ApplicationRepository;
import platform.security.Actor;
import platform.storage.FileDownload;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Export des candidatures d'une offre (CSV ou Excel), avec les mêmes filtres que la liste. */
@Service
@RequiredArgsConstructor
public class ApplicationExportService {

    private static final int MAX_ROWS = 5000;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final String CSV_TYPE = "text/csv;charset=UTF-8";
    private static final String XLSX_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private static final List<String> HEADERS = List.of(
            "Nom", "Prénom", "E-mail", "Téléphone", "Ville", "Pays", "Titre du profil",
            "Étape", "Statut", "Note (/5)", "Étiquettes", "Date de candidature", "Source", "Critère éliminatoire");

    private final RecruiterApplicationService applications;
    private final AuditService audit;
    private final ApplicationRepository applicationRepository;
    private final AppClock clock;

    @Transactional                                       // écriture : l'export est journalisé (10.5)
    public FileDownload export(Actor actor, Long jobId, ApplicationFilters filters, ExportFormat format) {
        Job job = applications.findJob(actor, jobId);
        Page<Application> page = applicationRepository.findAll(applications.specFor(job, filters),
                PageRequest.of(0, MAX_ROWS));
        if (page.getTotalElements() > MAX_ROWS) {
            throw new BusinessException("Trop de candidatures à exporter (" + page.getTotalElements()
                    + "). Affinez les filtres pour rester sous " + MAX_ROWS + ".");
        }
        List<List<String>> rows = page.getContent().stream().map(ApplicationExportService::row).toList();

        String baseName = "candidatures-" + slug(job.getTitle()) + "-" + clock.today().format(FILE_DATE);
        byte[] bytes = format == ExportFormat.XLSX ? xlsx(job.getTitle(), rows) : csv(rows);
        String fileName = baseName + (format == ExportFormat.XLSX ? ".xlsx" : ".csv");
        audit.record(AuditAction.EXPORT_CANDIDATURES, "JOB", job.getId(), actor.companyId(), format + ", " + rows.size() + " ligne(s)");
        return new FileDownload(new ByteArrayResource(bytes), fileName, format == ExportFormat.XLSX ? XLSX_TYPE : CSV_TYPE);
    }

    // =================== Lignes ===================

    private static List<String> row(Application a) {
        CandidateProfile c = a.getCandidate();
        return List.of(
                c.getLastName(), c.getFirstName(), c.getUser().getEmail(), nz(c.getPhone()),
                nz(c.getCity()), nz(c.getCountry()), nz(c.getHeadline()),
                a.getStage() == null ? "" : a.getStage().getName(),
                statusLabel(a.getStatus()),
                a.getRating() == null ? "" : a.getRating().toString(),
                String.join(", ", a.getTags()),
                a.getAppliedAt() == null ? "" : a.getAppliedAt().format(DATE),
                sourceLabel(a.getSource()),
                a.isKnockoutFlagged() ? "Non rempli" : "");
    }

    // =================== CSV ===================

    /** Séparateur « ; » et BOM UTF-8 : le fichier s'ouvre correctement dans Excel en français. */
    private static byte[] csv(List<List<String>> rows) {
        StringBuilder sb = new StringBuilder("﻿");
        appendCsvLine(sb, HEADERS);
        rows.forEach(r -> appendCsvLine(sb, r));
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void appendCsvLine(StringBuilder sb, List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) sb.append(';');
            sb.append(csvCell(cells.get(i)));
        }
        sb.append("\r\n");
    }

    private static String csvCell(String value) {
        String v = neutralizeFormula(value);
        boolean quote = v.contains(";") || v.contains("\"") || v.contains("\n") || v.contains("\r");
        return quote ? "\"" + v.replace("\"", "\"\"") + "\"" : v;
    }

    /**
     * Injection de formules (OWASP « CSV Injection ») : une valeur saisie par un candidat qui commence
     * par = + - @ serait exécutée comme formule par le tableur. On la préfixe d'une apostrophe.
     */
    private static String neutralizeFormula(String v) {
        if (v.isEmpty()) return v;
        char first = v.charAt(0);
        return first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r'
                ? "'" + v : v;
    }

    // =================== Excel ===================

    /** Les cellules sont écrites comme du texte : aucune formule ne peut être interprétée. */
    private static byte[] xlsx(String jobTitle, List<List<String>> rows) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Candidatures");

            Font bold = wb.createFont();
            bold.setBold(true);
            CellStyle headerStyle = wb.createCellStyle();
            headerStyle.setFont(bold);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row title = sheet.createRow(0);
            title.createCell(0).setCellValue("Candidatures – " + jobTitle);
            title.getCell(0).setCellStyle(headerStyle);

            Row header = sheet.createRow(2);
            for (int i = 0; i < HEADERS.size(); i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(HEADERS.get(i));
                cell.setCellStyle(headerStyle);
            }
            for (int r = 0; r < rows.size(); r++) {
                Row row = sheet.createRow(r + 3);
                List<String> cells = rows.get(r);
                for (int i = 0; i < cells.size(); i++) {
                    row.createCell(i).setCellValue(cells.get(i));
                }
            }
            sheet.createFreezePane(0, 3);                              // en-têtes toujours visibles
            if (!rows.isEmpty()) {
                sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(2, rows.size() + 2, 0, HEADERS.size() - 1));
            }
            for (int i = 0; i < HEADERS.size(); i++) {
                sheet.autoSizeColumn(i);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Échec de la génération du fichier Excel", e);
        }
    }

    // =================== Outils ===================

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static String statusLabel(ApplicationStatus s) {
        return switch (s) {
            case RECUE -> "Reçue";
            case EN_COURS -> "En cours d'examen";
            case EMBAUCHEE -> "Embauché(e)";
            case REJETEE -> "Non retenue";
            case RETIREE -> "Retirée";
        };
    }

    private static String sourceLabel(ApplicationSource s) {
        return switch (s) {
            case PLATEFORME -> "Plateforme";
            case COOPTATION -> "Cooptation";
            case MANUEL -> "Ajout manuel";
            case RESEAUX_SOCIAUX -> "Réseaux sociaux";
            case AUTRE -> "Autre";
            case VIVIER -> "Vivier de talents";
        };
    }

    /** « Développeur Java (H/F) » → « developpeur-java-h-f ». */
    private static String slug(String s) {
        String ascii = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String slug = ascii.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return slug.isEmpty() ? "offre" : slug.substring(0, Math.min(slug.length(), 50));
    }
}
