package platform.services;

import platform.enums.AuditAction;
import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.response.RecruitmentStats;
import platform.enums.ApplicationSource;
import platform.enums.ApplicationStatus;
import platform.enums.ReportFormat;
import platform.repositories.CompanyRepository;
import platform.security.Actor;
import platform.storage.FileDownload;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Export des indicateurs du tableau de bord (9.6), avec les mêmes filtres (période, offre).
 * <ul>
 *   <li>Excel : un onglet par indicateur ; les cellules de texte ne sont jamais interprétées comme des formules.</li>
 *   <li>PDF : rapport texte et tableaux (polices standard PDF, sans graphique).</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class StatsReportService {

    private static final String XLSX_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter LONG = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH);

    private final RecruitmentStatsService statsService;
    private final AuditService audit;
    private final CompanyRepository companyRepository;
    private final AppClock clock;

    /** Un tableau du rapport : titre, en-têtes et lignes, utilisé tel quel en Excel et en PDF. */
    private record Table(String title, List<String> headers, List<List<String>> rows) {}

    @Transactional                                       // écriture : l'export est journalisé (10.5)
    public FileDownload export(Actor actor, LocalDate from, LocalDate to, Long jobId, ReportFormat format) {
        RecruitmentStats s = statsService.compute(actor, from, to, jobId);
        String company = companyRepository.findById(actor.companyId()).map(c -> c.getName()).orElse("");
        String scope = s.period().jobTitle() == null ? "Toutes les offres" : "Offre « " + s.period().jobTitle() + " »";
        String subtitle = company + " – " + scope + " – du " + s.period().from().format(LONG) + " au " + s.period().to().format(LONG);
        List<Table> tables = tables(s);
        String base = "rapport-recrutement-" + s.period().from() + "-au-" + s.period().to();
        audit.record(AuditAction.EXPORT_RAPPORT, jobId == null ? "COMPANY" : "JOB", jobId == null ? actor.companyId() : jobId,
                actor.companyId(), format + ", du " + s.period().from() + " au " + s.period().to());
        return format == ReportFormat.PDF
                ? new FileDownload(new ByteArrayResource(pdf(subtitle, tables)), base + ".pdf", "application/pdf")
                : new FileDownload(new ByteArrayResource(xlsx(subtitle, tables)), base + ".xlsx", XLSX_TYPE);
    }

    // =================== Contenu (commun aux deux formats) ===================

    private List<Table> tables(RecruitmentStats s) {
        List<Table> tables = new ArrayList<>();
        RecruitmentStats.Totals t = s.totals();
        RecruitmentStats.TimeToHire h = s.timeToHire();
        List<List<String>> summary = new ArrayList<>(List.of(
                List.of("Candidatures reçues", n(t.applications())),
                List.of("Reçues ou en cours d'examen", n(t.inProgress())),
                List.of("Embauchées (parmi les reçues)", n(t.hired())),
                List.of("Non retenues", n(t.rejected())),
                List.of("Retirées par le candidat", n(t.withdrawn())),
                List.of("Embauches prononcées sur la période", n(h.hires())),
                List.of("Délai moyen d'embauche (jours)", d(h.averageDays())),
                List.of("Délai médian d'embauche (jours)", d(h.medianDays()))));
        if (s.period().jobId() == null) summary.add(List.of("Offres publiées (aujourd'hui)", n(t.publishedJobs())));
        tables.add(new Table("Résumé", List.of("Indicateur", "Valeur"), summary));

        tables.add(new Table("Entonnoir", List.of("Étape", "Candidatures", "Part du total (%)", "Passage depuis l'étape précédente (%)"),
                s.conversion().stream().map(c -> List.of(c.label(), n(c.count()), d(c.rate()),
                        "RECUES".equals(c.key()) ? "" : d(c.fromPrevious()))).toList()));

        String unit = switch (s.period().granularity()) { case "DAY" -> "Jour"; case "WEEK" -> "Semaine du"; default -> "Mois"; };
        tables.add(new Table("Chronologie", List.of(unit, "Candidatures reçues"),
                s.timeline().stream().map(b -> List.of(
                        "MONTH".equals(s.period().granularity()) ? b.start().format(DateTimeFormatter.ofPattern("MM/yyyy")) : b.start().format(DAY),
                        n(b.applications()))).toList()));

        tables.add(new Table("Sources", List.of("Source", "Candidatures"),
                s.bySource().stream().map(x -> List.of(sourceLabel(x.source()), n(x.count()))).toList()));

        if (s.period().jobId() == null) {
            tables.add(new Table("Offres", List.of("Offre", "Candidatures", "Embauchées"),
                    s.byJob().stream().map(j -> List.of(j.title(), n(j.applications()), n(j.hired()))).toList()));
        } else {
            tables.add(new Table("Étapes", List.of("Étape", "Actuellement", "Atteinte par"),
                    s.byStage().stream().map(x -> List.of(x.name(), n(x.current()), n(x.reached()))).toList()));
        }
        tables.add(new Table("Statuts", List.of("Statut", "Candidatures"),
                s.byStatus().stream().map(x -> List.of(statusLabel(x.status()), n(x.count()))).toList()));
        return tables;
    }

    // =================== Excel ===================

    private byte[] xlsx(String subtitle, List<Table> tables) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Font bold = wb.createFont();
            bold.setBold(true);
            CellStyle header = wb.createCellStyle();
            header.setFont(bold);
            header.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            CellStyle titleStyle = wb.createCellStyle();
            titleStyle.setFont(bold);

            for (Table t : tables) {
                Sheet sheet = wb.createSheet(t.title());
                Row r0 = sheet.createRow(0);
                r0.createCell(0).setCellValue(t.title() + " – " + subtitle);
                r0.getCell(0).setCellStyle(titleStyle);
                sheet.createRow(1).createCell(0).setCellValue("Généré le " + clock.today().format(DAY));
                Row h = sheet.createRow(3);
                for (int i = 0; i < t.headers().size(); i++) {
                    Cell c = h.createCell(i);
                    c.setCellValue(t.headers().get(i));
                    c.setCellStyle(header);
                }
                for (int r = 0; r < t.rows().size(); r++) {
                    Row row = sheet.createRow(r + 4);
                    List<String> cells = t.rows().get(r);
                    for (int i = 0; i < cells.size(); i++) {
                        String v = cells.get(i);
                        Cell c = row.createCell(i);
                        // les nombres restent des nombres (triables) ; le texte n'est jamais une formule
                        if (i > 0 && v.matches("-?\\d+(\\.\\d+)?")) c.setCellValue(Double.parseDouble(v));
                        else c.setCellValue(neutralizeFormula(v));
                    }
                }
                sheet.createFreezePane(0, 4);
                for (int i = 0; i < t.headers().size(); i++) sheet.autoSizeColumn(i);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Échec de la génération du fichier Excel", e);
        }
    }

    // =================== PDF ===================

    private static final float MARGIN = 50;
    private static final float LINE = 15;

    /** Écriture ligne à ligne avec saut de page automatique. */
    private static final class PdfWriter implements AutoCloseable {
        final PDDocument doc;
        PDPageContentStream cs;
        float y;
        final PDFont regular = PDType1Font.HELVETICA;
        final PDFont bold = PDType1Font.HELVETICA_BOLD;

        PdfWriter(PDDocument doc) throws IOException {
            this.doc = doc;
            newPage();
        }

        void newPage() throws IOException {
            if (cs != null) cs.close();
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            cs = new PDPageContentStream(doc, page);
            y = PDRectangle.A4.getHeight() - MARGIN;
        }

        void ensure(float needed) throws IOException {
            if (y - needed < MARGIN) newPage();
        }

        void text(float x, String value, PDFont font, float size) throws IOException {
            cs.beginText();
            cs.setFont(font, size);
            cs.newLineAtOffset(x, y);
            cs.showText(safe(value, font));
            cs.endText();
        }

        void rule() throws IOException {
            cs.setLineWidth(0.5f);
            cs.moveTo(MARGIN, y + 4);
            cs.lineTo(PDRectangle.A4.getWidth() - MARGIN, y + 4);
            cs.stroke();
        }

        @Override
        public void close() throws IOException {
            if (cs != null) cs.close();
        }
    }

    private byte[] pdf(String subtitle, List<Table> tables) {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            try (PdfWriter w = new PdfWriter(doc)) {
                w.text(MARGIN, "Rapport de recrutement", w.bold, 18);
                w.y -= 22;
                w.text(MARGIN, subtitle, w.regular, 10);
                w.y -= LINE;
                w.text(MARGIN, "Généré le " + clock.today().format(LONG), w.regular, 9);
                w.y -= LINE * 2;
                float width = PDRectangle.A4.getWidth() - 2 * MARGIN;
                for (Table t : tables) {
                    if (t.title().equals("Chronologie") && t.rows().size() > 40) continue;   // détail trop long : Excel
                    w.ensure(LINE * 4);
                    w.text(MARGIN, t.title(), w.bold, 12);
                    w.y -= LINE + 2;
                    float[] cols = columns(t.headers().size(), width);
                    row(w, t.headers(), cols, w.bold);
                    w.rule();
                    if (t.rows().isEmpty()) {
                        w.text(MARGIN, "Aucune donnée sur la période.", w.regular, 9);
                        w.y -= LINE;
                    }
                    for (List<String> r : t.rows()) {
                        w.ensure(LINE);
                        row(w, r, cols, w.regular);
                    }
                    w.y -= LINE;
                }
                w.ensure(LINE * 3);
                w.text(MARGIN, "Candidatures comptées : reçues sur la période. Délai d'embauche : embauches prononcées sur la période.", w.regular, 8);
                w.y -= 11;
                w.text(MARGIN, "Les évaluations des candidats n'entrent pas dans ces indicateurs.", w.regular, 8);
            }
            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Échec de la génération du PDF", e);
        }
    }

    /** Première colonne large (libellés), les autres égales. */
    private static float[] columns(int count, float width) {
        float[] x = new float[count];
        float first = count == 1 ? width : width * (count > 3 ? 0.40f : 0.55f);
        float other = count == 1 ? 0 : (width - first) / (count - 1);
        for (int i = 0; i < count; i++) x[i] = MARGIN + (i == 0 ? 0 : first + other * (i - 1));
        return x;
    }

    private static void row(PdfWriter w, List<String> cells, float[] cols, PDFont font) throws IOException {
        float size = 9;
        for (int i = 0; i < cells.size(); i++) {
            float maxWidth = (i + 1 < cols.length ? cols[i + 1] : PDRectangle.A4.getWidth() - MARGIN) - cols[i] - 6;
            w.text(cols[i], fit(cells.get(i), font, size, maxWidth), font, size);
        }
        w.y -= LINE;
    }

    /** Coupe un texte trop long pour sa colonne (avec « ... »). */
    private static String fit(String value, PDFont font, float size, float maxWidth) throws IOException {
        String v = safe(value, font);
        if (font.getStringWidth(v) / 1000 * size <= maxWidth) return v;
        while (v.length() > 1 && font.getStringWidth(v + "...") / 1000 * size > maxWidth) v = v.substring(0, v.length() - 1);
        return v + "...";
    }

    /** Les polices standard PDF ne couvrent que l'alphabet latin courant : tout autre caractère devient « ? ». */
    private static String safe(String value, PDFont font) {
        StringBuilder sb = new StringBuilder();
        value.codePoints().forEach(cp -> {
            String ch = new String(Character.toChars(cp));
            try {
                font.encode(ch);
                sb.append(ch);
            } catch (Exception e) {
                sb.append(cp == '’' ? "'" : "?");
            }
        });
        return sb.toString();
    }

    // =================== Outils ===================

    private static String n(long v) {
        return String.valueOf(v);
    }

    private static String d(BigDecimal v) {
        return v == null ? "" : v.stripTrailingZeros().toPlainString();
    }

    private static String neutralizeFormula(String v) {
        if (v.isEmpty()) return v;
        char first = v.charAt(0);
        return first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r' ? "'" + v : v;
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

    private static String statusLabel(ApplicationStatus s) {
        return switch (s) {
            case RECUE -> "Reçue";
            case EN_COURS -> "En cours d'examen";
            case EMBAUCHEE -> "Embauchée";
            case REJETEE -> "Non retenue";
            case RETIREE -> "Retirée";
        };
    }
}
