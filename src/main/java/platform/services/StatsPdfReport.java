package platform.services;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import platform.configs.Branding;
import platform.dto.response.RecruitmentStats;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Rapport de recrutement au format PDF (export du tableau de bord, 9.6) : en-tête, indicateurs clés,
 * entonnoir, chronologie et sources en barres, tableaux par offre (ou par étape) et par statut, pagination.
 * <ul>
 *   <li>Une seule couleur de série (#2b62a8, bleu de la charte, contrasté sur fond blanc) ; valeurs et libellés en couleur de texte.</li>
 *   <li>Chiffres à la française (virgule décimale) et alignés à droite dans les tableaux.</li>
 *   <li>Police standard Helvetica (alphabet latin, accents français) : un caractère hors de cet alphabet devient « ? ».</li>
 * </ul>
 */
final class StatsPdfReport {

    // ---- mise en page (points PDF : 1/72 de pouce)
    private static final float W = PDRectangle.A4.getWidth();
    private static final float H = PDRectangle.A4.getHeight();
    private static final float M = 44;                      // marges
    private static final float CONTENT = W - 2 * M;
    private static final float FOOTER = 34;                 // place réservée au pied de page

    // ---- couleurs (mêmes valeurs que le thème clair du site)
    private static final Color INK = new Color(0x161c2b);
    private static final Color MUTED = new Color(0x4a5468);
    private static final Color PRIMARY = new Color(0x1d4f91);
    private static final Color SERIES = new Color(0x2b62a8);
    private static final Color SURFACE_2 = new Color(0xf1f3f6);
    private static final Color TRACK = new Color(0xe4e8ee);
    private static final Color BORDER = new Color(0xe2e6ec);

    private static final PDFont REG = PDType1Font.HELVETICA;
    private static final PDFont BOLD = PDType1Font.HELVETICA_BOLD;
    private static final DateTimeFormatter LONG = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH);
    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH);

    private final PDDocument doc = new PDDocument();
    private PDPageContentStream cs;
    private float y;

    private StatsPdfReport() {}

    /** Produit le PDF. {@code scope} : « Toutes les offres » ou l'offre choisie. */
    static byte[] render(RecruitmentStats s, String company, String scope, java.time.LocalDate generatedOn) {
        StatsPdfReport r = new StatsPdfReport();
        try (r.doc; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            r.newPage();
            r.header(s, company, scope);
            r.kpis(s);
            r.funnel(s);
            r.timeline(s);
            r.sources(s);
            if (s.period().jobId() == null) {
                r.table("Résultats par offre", List.of("Offre", "Candidatures", "Embauchées"), new float[]{0.62f, 0.19f, 0.19f},
                        s.byJob().stream().map(j -> List.of(j.title(), n(j.applications()), n(j.hired()))).toList());
            } else {
                r.table("Étapes du pipeline", List.of("Étape", "Actuellement", "Atteinte par"), new float[]{0.62f, 0.19f, 0.19f},
                        s.byStage().stream().map(x -> List.of(x.name(), n(x.current()), n(x.reached()))).toList());
            }
            r.table("Candidatures par statut", List.of("Statut", "Candidatures"), new float[]{0.62f, 0.38f},
                    s.byStatus().stream().map(x -> List.of(statusLabel(x.status()), n(x.count()))).toList());
            r.notes();
            r.cs.close();
            r.footers(company, generatedOn);
            r.doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Échec de la génération du PDF", e);
        }
    }

    // =================== Sections ===================

    private void header(RecruitmentStats s, String company, String scope) throws IOException {
        // logo de la plateforme : carré bleu « A » (Azo), comme dans l'application
        fillRect(M, y - 22, 22, 22, PRIMARY);
        text(M + 6.5f, y - 16, "A", BOLD, 14, Color.WHITE);
        text(M + 30, y - 15, Branding.NAME + " · plateforme de recrutement", BOLD, 10, MUTED);
        y -= 50;
        text(M, y, "Rapport de recrutement", BOLD, 22, INK);
        y -= 20;
        text(M, y, fit(company + "  ·  " + scope, BOLD, 11, CONTENT), BOLD, 11, INK);
        y -= 15;
        text(M, y, "Période du " + s.period().from().format(LONG) + " au " + s.period().to().format(LONG), REG, 10, MUTED);
        y -= 12;
        line(M, y, W - M, y, BORDER, 1);
        y -= 18;
    }

    private void kpis(RecruitmentStats s) throws IOException {
        RecruitmentStats.Totals t = s.totals();
        RecruitmentStats.TimeToHire h = s.timeToHire();
        String[][] tiles = {
                {"Candidatures reçues", n(t.applications()), "sur la période"},
                {"À traiter ou en cours", n(t.inProgress()), "parmi les reçues"},
                {"Embauchées", n(t.hired()), n(t.rejected()) + " non retenue(s), " + n(t.withdrawn()) + " retirée(s)"},
                {"Délai moyen d'embauche", h.averageDays() == null ? "—" : d(h.averageDays()) + " j",
                        h.medianDays() == null ? "aucune embauche sur la période" : "médiane " + d(h.medianDays()) + " j · " + n(h.hires()) + " embauche(s)"},
        };
        float gap = 10, tw = (CONTENT - gap * 3) / 4, th = 62;
        for (int i = 0; i < tiles.length; i++) {
            float x = M + i * (tw + gap);
            fillRect(x, y - th, tw, th, SURFACE_2);
            text(x + 10, y - 16, fit(tiles[i][0], REG, 8.5f, tw - 20), REG, 8.5f, MUTED);
            text(x + 10, y - 38, tiles[i][1], BOLD, 20, INK);
            text(x + 10, y - 53, fit(tiles[i][2], REG, 7.5f, tw - 20), REG, 7.5f, MUTED);
        }
        y -= th + 24;
    }

    private void funnel(RecruitmentStats s) throws IOException {
        List<RecruitmentStats.ConversionStep> steps = s.conversion();
        sectionTitle("Entonnoir de recrutement", "Une étape compte aussi les candidatures allées plus loin.", 20 + steps.size() * 26);
        long max = steps.isEmpty() ? 0 : Math.max(1, steps.get(0).count());
        float labelW = 130, valueW = 140, barW = CONTENT - labelW - valueW;
        boolean first = true;
        for (RecruitmentStats.ConversionStep c : steps) {
            text(M, y - 11, fit(c.label(), REG, 9.5f, labelW - 8), REG, 9.5f, INK);
            fillRect(M + labelW, y - 15, barW, 14, TRACK);
            float w = barW * c.count() / (float) max;
            if (c.count() > 0) fillRect(M + labelW, y - 15, Math.max(2, w), 14, SERIES);
            float vx = M + labelW + barW + 10;
            if (first || c.rate() == null) {
                text(vx, y - 11, n(c.count()), BOLD, 9.5f, INK);
            } else {
                // 1re ligne : nombre et part des reçues ; 2e ligne : passage depuis l'étape précédente
                text(vx, y - 7, n(c.count()), BOLD, 9.5f, INK);
                text(vx + width(n(c.count()), BOLD, 9.5f) + 6, y - 7, d(c.rate()) + " % des reçues", REG, 8.5f, INK);
                if (c.fromPrevious() != null)
                    text(vx, y - 18, fit(d(c.fromPrevious()) + " % de l'étape précédente", REG, 7.5f, valueW - 10), REG, 7.5f, MUTED);
            }
            first = false;
            y -= 26;
        }
        y -= 12;
    }

    private void timeline(RecruitmentStats s) throws IOException {
        List<RecruitmentStats.Bucket> b = s.timeline();
        String unit = switch (s.period().granularity()) { case "DAY" -> "par jour"; case "WEEK" -> "par semaine"; default -> "par mois"; };
        float chartH = 110;
        sectionTitle("Candidatures reçues " + unit, null, chartH + 40);
        if (b.isEmpty()) { empty(); return; }
        long max = b.stream().mapToLong(RecruitmentStats.Bucket::applications).max().orElse(0);
        long top = niceMax(max);
        float axisX = M + 22, plotW = CONTENT - 22, base = y - chartH;
        // grille horizontale (0, moitié, maximum) et graduations
        for (long v : new long[]{0, top / 2, top}) {
            float gy = base + chartH * v / (float) top;
            line(axisX, gy, W - M, gy, v == 0 ? new Color(0xc3cad5) : BORDER, 0.6f);
            textRight(axisX - 4, gy - 3, n(v), REG, 7.5f, MUTED);
        }
        float slot = plotW / b.size(), bw = Math.min(24, slot * 0.62f);
        int every = Math.max(1, (int) Math.ceil(b.size() / 9.0));    // au plus ~9 dates sous l'axe
        for (int i = 0; i < b.size(); i++) {
            RecruitmentStats.Bucket k = b.get(i);
            float x = axisX + slot * i + (slot - bw) / 2;
            float h = chartH * k.applications() / (float) top;
            if (k.applications() > 0) fillRect(x, base, bw, Math.max(1.5f, h), SERIES);
            if (k.applications() == max && max > 0) textCenter(x + bw / 2, base + h + 3, n(k.applications()), BOLD, 7.5f, INK);
            if (i % every == 0) {
                String label = "MONTH".equals(s.period().granularity())
                        ? k.start().format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.FRENCH)) : k.start().format(SHORT);
                textCenter(x + bw / 2, base - 11, label, REG, 7.5f, MUTED);
            }
        }
        y = base - 42;
    }

    private void sources(RecruitmentStats s) throws IOException {
        List<RecruitmentStats.SourceCount> src = s.bySource();
        sectionTitle("Origine des candidatures", null, 20 + Math.max(1, src.size()) * 22);
        if (src.isEmpty()) { empty(); return; }
        long max = src.stream().mapToLong(RecruitmentStats.SourceCount::count).max().orElse(1);
        long total = src.stream().mapToLong(RecruitmentStats.SourceCount::count).sum();
        float labelW = 140, valueW = 90, barW = CONTENT - labelW - valueW;
        for (RecruitmentStats.SourceCount c : src) {
            text(M, y - 10, sourceLabel(c.source()), REG, 9.5f, INK);
            float w = barW * c.count() / (float) Math.max(1, max);
            fillRect(M + labelW, y - 13, Math.max(2, w), 12, SERIES);
            String pct = total == 0 ? "" : "  ·  " + d(BigDecimal.valueOf(c.count() * 100.0 / total).setScale(1, RoundingMode.HALF_UP)) + " %";
            text(M + labelW + w + 8, y - 10, n(c.count()) + pct, REG, 8.5f, INK);
            y -= 22;
        }
        y -= 12;
    }

    /** Tableau : en-tête sur fond gris, lignes alternées, nombres alignés à droite. */
    private void table(String title, List<String> headers, float[] ratios, List<List<String>> rows) throws IOException {
        sectionTitle(title, null, 22 + 20 * Math.min(3, Math.max(1, rows.size())));
        float rowH = 19;
        float[] xs = new float[ratios.length + 1];
        xs[0] = M;
        for (int i = 0; i < ratios.length; i++) xs[i + 1] = xs[i] + CONTENT * ratios[i];
        Function<Integer, Boolean> numeric = i -> i > 0;

        Runnable drawHeader = () -> {
            try {
                fillRect(M, y - rowH, CONTENT, rowH, SURFACE_2);
                for (int i = 0; i < headers.size(); i++) {
                    String hdr = headers.get(i).toUpperCase(Locale.FRENCH);
                    if (numeric.apply(i)) textRight(xs[i + 1] - 8, y - 12.5f, hdr, BOLD, 7.5f, MUTED);
                    else text(xs[i] + 8, y - 12.5f, hdr, BOLD, 7.5f, MUTED);
                }
                y -= rowH;
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        };
        drawHeader.run();
        if (rows.isEmpty()) {
            text(M + 8, y - 13, "Aucune donnée sur la période.", REG, 9, MUTED);
            y -= rowH;
        }
        for (int r = 0; r < rows.size(); r++) {
            if (y - rowH < M + FOOTER) {               // saut de page : on répète l'en-tête du tableau
                newPage();
                drawHeader.run();
            }
            if (r % 2 == 1) fillRect(M, y - rowH, CONTENT, rowH, new Color(0xf7f8fa));
            List<String> cells = rows.get(r);
            for (int i = 0; i < cells.size(); i++) {
                float cw = xs[i + 1] - xs[i] - 16;
                if (numeric.apply(i)) textRight(xs[i + 1] - 8, y - 13, fit(cells.get(i), REG, 9, cw), REG, 9, INK);
                else text(xs[i] + 8, y - 13, fit(cells.get(i), REG, 9, cw), REG, 9, INK);
            }
            line(M, y - rowH, W - M, y - rowH, BORDER, 0.5f);
            y -= rowH;
        }
        y -= 22;
    }

    private void notes() throws IOException {
        ensure(40);
        text(M, y, "Candidatures comptées : reçues sur la période. Délai d'embauche : embauches prononcées sur la période.", REG, 8, MUTED);
        y -= 11;
        text(M, y, "Les évaluations des candidats n'entrent pas dans ces indicateurs (RG10).", REG, 8, MUTED);
    }

    /** Pied de page de chaque page : entreprise, date, « Page x / n » (ajouté une fois le nombre de pages connu). */
    private void footers(String company, java.time.LocalDate generatedOn) throws IOException {
        int total = doc.getNumberOfPages();
        for (int i = 0; i < total; i++) {
            PDPage page = doc.getPage(i);
            try (PDPageContentStream f = new PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
                cs = f;
                line(M, 30, W - M, 30, BORDER, 0.6f);
                text(M, 18, fit("Rapport de recrutement · " + company + " · généré le " + generatedOn.format(LONG), REG, 7.5f, CONTENT - 80),
                        REG, 7.5f, MUTED);
                textRight(W - M, 18, "Page " + (i + 1) + " / " + total, REG, 7.5f, MUTED);
            }
        }
    }

    // =================== Outils de dessin ===================

    private void newPage() throws IOException {
        if (cs != null) cs.close();
        PDPage page = new PDPage(PDRectangle.A4);
        doc.addPage(page);
        cs = new PDPageContentStream(doc, page);
        y = H - M;
    }

    private void ensure(float needed) throws IOException {
        if (y - needed < M + FOOTER) newPage();
    }

    /** Titre de section ; garde le titre avec le début de son contenu ({@code keep} points). */
    private void sectionTitle(String title, String note, float keep) throws IOException {
        ensure(Math.min(keep + 30, H - 2 * M - FOOTER));
        text(M, y, title, BOLD, 12.5f, INK);
        if (note != null) textRight(W - M, y, note, REG, 7.5f, MUTED);
        y -= 18;
    }

    private void empty() throws IOException {
        text(M, y - 10, "Aucune donnée sur la période.", REG, 9, MUTED);
        y -= 30;
    }

    private void text(float x, float yy, String s, PDFont font, float size, Color c) throws IOException {
        cs.beginText();
        cs.setFont(font, size);
        cs.setNonStrokingColor(c);
        cs.newLineAtOffset(x, yy);
        cs.showText(safe(s, font));
        cs.endText();
    }

    private void textRight(float right, float yy, String s, PDFont font, float size, Color c) throws IOException {
        text(right - width(s, font, size), yy, s, font, size, c);
    }

    private void textCenter(float center, float yy, String s, PDFont font, float size, Color c) throws IOException {
        text(center - width(s, font, size) / 2, yy, s, font, size, c);
    }

    private void fillRect(float x, float yy, float w, float h, Color c) throws IOException {
        cs.setNonStrokingColor(c);
        cs.addRect(x, yy, w, h);
        cs.fill();
    }

    private void line(float x1, float y1, float x2, float y2, Color c, float width) throws IOException {
        cs.setStrokingColor(c);
        cs.setLineWidth(width);
        cs.moveTo(x1, y1);
        cs.lineTo(x2, y2);
        cs.stroke();
    }

    private static float width(String s, PDFont font, float size) throws IOException {
        return font.getStringWidth(safe(s, font)) / 1000 * size;
    }

    /** Coupe un texte trop long avec « … ». */
    private static String fit(String value, PDFont font, float size, float maxWidth) throws IOException {
        String v = safe(value, font);
        if (width(v, font, size) <= maxWidth) return v;
        while (v.length() > 1 && width(v + "…", font, size) > maxWidth) v = v.substring(0, v.length() - 1);
        return v.stripTrailing() + "…";
    }

    /** Les polices standard couvrent l'alphabet latin (accents français compris) ; tout autre caractère devient « ? ». */
    private static String safe(String value, PDFont font) {
        StringBuilder sb = new StringBuilder();
        value.codePoints().forEach(cp -> {
            String ch = new String(Character.toChars(cp));
            try {
                font.encode(ch);
                sb.append(ch);
            } catch (Exception e) {
                sb.append(cp == '’' ? "'" : cp == ' ' ? " " : "?");
            }
        });
        return sb.toString();
    }

    /** Maximum « rond » de l'axe : 4, 5, 10, 20, 50… (au moins 2, pour une graduation à la moitié). */
    private static long niceMax(long max) {
        if (max <= 2) return 2;
        long[] steps = {4, 6, 8, 10, 12, 16, 20, 30, 40, 50, 60, 80, 100};
        long scale = 1;
        while (true) {
            for (long st : steps) if (st * scale >= max) return st * scale;
            scale *= 10;
        }
    }

    /** Entier avec séparateur des milliers (espace insécable). */
    private static String n(long v) {
        String raw = Long.toString(Math.abs(v));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            if (i > 0 && (raw.length() - i) % 3 == 0) sb.append(' ');
            sb.append(raw.charAt(i));
        }
        return (v < 0 ? "-" : "") + sb;
    }

    /** Décimal à la française : 24,3 (sans zéro inutile). */
    private static String d(BigDecimal v) {
        return v == null ? "" : v.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private static String sourceLabel(platform.enums.ApplicationSource s) {
        return switch (s) {
            case PLATEFORME -> "Plateforme";
            case COOPTATION -> "Cooptation";
            case MANUEL -> "Ajout manuel";
            case RESEAUX_SOCIAUX -> "Réseaux sociaux";
            case AUTRE -> "Autre";
            case VIVIER -> "Vivier de talents";
        };
    }

    private static String statusLabel(platform.enums.ApplicationStatus s) {
        return switch (s) {
            case RECUE -> "Reçue";
            case EN_COURS -> "En cours d'examen";
            case EMBAUCHEE -> "Embauchée";
            case REJETEE -> "Non retenue";
            case RETIREE -> "Retirée";
        };
    }
}
