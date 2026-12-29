package platform.services;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Fiche d'un candidat en PDF (A4, une ou plusieurs pages) : en-tête (nom, titre, coordonnées), blocs libres
 * (ex. la candidature : poste, message, réponses), profil, compétences avec niveau, expériences, formations, langues.
 * Sert à la « Fiche candidat » des recruteurs et aux CV des données de démonstration.
 * Police Helvetica (WinAnsi) : les accents français s'affichent ; tout autre caractère devient « ? ».
 */
public final class CandidateSheetPdf {

    public record Skill(String name, String level) {}
    public record Experience(String title, String company, String location, LocalDate start, LocalDate end, String description) {}
    public record Education(String degree, String institution, String field, LocalDate start, LocalDate end, String description) {}
    /** Bloc libre : titre de section et paragraphes (une ligne vide les sépare). */
    public record Block(String title, List<String> paragraphs) {}

    public record Data(String firstName, String lastName, String headline, String city, String country, String email, String phone,
                       List<String> links, List<Block> intro, String summary, List<Skill> skills, List<Experience> experiences,
                       List<Education> education, List<String> languages, String title, String footer) {}

    private static final float W = PDRectangle.A4.getWidth();
    private static final float H = PDRectangle.A4.getHeight();
    private static final float M = 54;
    private static final float CONTENT = W - 2 * M;
    private static final float BOTTOM = 66;                       // au-dessus du pied de page

    private static final Color INK = new Color(0x161c2b);
    private static final Color MUTED = new Color(0x4a5468);
    private static final Color PRIMARY = new Color(0x1d4f91);
    private static final Color BAND = new Color(0xeaf0f8);
    private static final Color BORDER = new Color(0xc9d0da);
    private static final Color CHIP = new Color(0xf1f3f6);

    private static final PDFont REG = PDType1Font.HELVETICA;
    private static final PDFont BOLD = PDType1Font.HELVETICA_BOLD;
    private static final PDFont ITALIC = PDType1Font.HELVETICA_OBLIQUE;
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM yyyy", Locale.FRENCH);

    private final PDDocument doc;
    private PDPageContentStream cs;
    private float y;
    private boolean hideEmpty;

    private CandidateSheetPdf(PDDocument doc) {
        this.doc = doc;
    }

    public static byte[] render(Data d) {
        return render(d, false);
    }

    /** {@code hideEmpty} : une rubrique vide est omise (CV) au lieu d'afficher « Aucune … renseignée » (fiche). */
    public static byte[] render(Data d, boolean hideEmpty) {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CandidateSheetPdf r = new CandidateSheetPdf(doc);
            r.hideEmpty = hideEmpty;
            r.draw(d);
            r.cs.close();
            r.footers(d.footer());
            doc.getDocumentInformation().setTitle(safe(d.title() + " - " + d.firstName() + " " + d.lastName(), REG));
            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Fiche du candidat impossible à générer", e);
        }
    }

    private void draw(Data d) throws IOException {
        newPage();
        // ---- en-tête sur bandeau (première page)
        float bandH = d.links().isEmpty() ? 112 : 128;
        rect(0, H - bandH, W, bandH, BAND);
        rect(0, H - bandH, 6, bandH, PRIMARY);
        y = H - 48;
        text(M, y, fit(d.firstName() + " " + d.lastName().toUpperCase(Locale.FRENCH), BOLD, 24, CONTENT), BOLD, 24, INK);
        y -= 22;
        if (!blank(d.headline())) {
            text(M, y, fit(d.headline(), BOLD, 12.5f, CONTENT), BOLD, 12.5f, PRIMARY);
            y -= 18;
        } else {
            y -= 4;
        }
        String place = String.join(", ", nonBlank(d.city(), d.country()));
        text(M, y, fit(String.join("   ·   ", nonBlank(place, d.phone(), d.email())), REG, 9.5f, CONTENT), REG, 9.5f, MUTED);
        if (!d.links().isEmpty()) {
            y -= 15;
            text(M, y, fit(String.join("   ·   ", d.links()), REG, 9, CONTENT), REG, 9, MUTED);
        }
        y = H - bandH - 30;

        for (Block b : d.intro()) {
            if (b.paragraphs().stream().allMatch(CandidateSheetPdf::blank)) continue;
            section(b.title());
            for (int i = 0; i < b.paragraphs().size(); i++) {
                if (i > 0) y -= 5;
                paragraph(b.paragraphs().get(i), REG, 10, INK);
            }
            y -= 10;
        }

        if (!blank(d.summary())) {
            section("Profil");
            paragraph(d.summary(), REG, 10, INK);
            y -= 10;
        }

        if (!(hideEmpty && d.skills().isEmpty())) section("Compétences");
        if (d.skills().isEmpty()) {
            if (!hideEmpty) empty("Aucune compétence renseignée.");
        } else {
            float x = M, chipH = 18;
            for (Skill sk : d.skills()) {
                String label = fit(sk.name() + (blank(sk.level()) ? "" : "  ·  " + sk.level()), REG, 9.5f, CONTENT - 18);
                float w = width(label, REG, 9.5f) + 18;
                if (x + w > W - M) { x = M; y -= chipH + 6; }
                if (x == M) ensure(chipH + 6);
                rect(x, y - chipH + 5, w, chipH, CHIP);
                text(x + 9, y - 7.5f, label, REG, 9.5f, INK);
                x += w + 6;
            }
            y -= chipH + 16;
        }

        if (!(hideEmpty && d.experiences().isEmpty())) section("Expérience professionnelle");
        if (d.experiences().isEmpty() && !hideEmpty) empty("Aucune expérience renseignée.");
        for (Experience e : d.experiences()) {
            ensure(44);
            String period = period(e.start(), e.end());
            textRight(W - M, y, period, REG, 9.5f, MUTED);
            text(M, y, fit(e.title(), BOLD, 11, CONTENT - width(period, REG, 9.5f) - 12), BOLD, 11, INK);
            y -= 14;
            text(M, y, fit(String.join(" — ", nonBlank(e.company(), e.location())), REG, 10, CONTENT), REG, 10, MUTED);
            y -= 15;
            if (!blank(e.description())) paragraph(e.description(), REG, 10, INK);
            y -= 10;
        }

        if (!(hideEmpty && d.education().isEmpty())) section("Formation");
        if (d.education().isEmpty() && !hideEmpty) empty("Aucune formation renseignée.");
        for (Education e : d.education()) {
            ensure(40);
            String period = (e.start() == null ? "" : e.start().getYear() + " – ") + (e.end() == null ? "" : e.end().getYear());
            textRight(W - M, y, period, REG, 9.5f, MUTED);
            text(M, y, fit(e.degree(), BOLD, 11, CONTENT - width(period, REG, 9.5f) - 12), BOLD, 11, INK);
            y -= 14;
            text(M, y, fit(String.join(" · ", nonBlank(e.institution(), e.field())), REG, 10, CONTENT), REG, 10, MUTED);
            y -= 15;
            if (!blank(e.description())) paragraph(e.description(), REG, 10, INK);
            y -= 8;
        }

        if (!d.languages().isEmpty()) {
            section("Langues");
            paragraph(String.join("   ·   ", d.languages()), REG, 10, INK);
        }
    }

    /** Pied de page de chaque page : mention et « Page x / n ». */
    private void footers(String footer) throws IOException {
        int total = doc.getNumberOfPages();
        for (int i = 0; i < total; i++) {
            try (PDPageContentStream f = new PDPageContentStream(doc, doc.getPage(i), PDPageContentStream.AppendMode.APPEND, true, true)) {
                cs = f;
                line(M, 46, W - M, 46);
                text(M, 32, fit(footer, ITALIC, 8, CONTENT - 60), ITALIC, 8, MUTED);
                if (total > 1) textRight(W - M, 32, "Page " + (i + 1) + " / " + total, REG, 8, MUTED);
            }
        }
    }

    // =================== Outils ===================

    private void newPage() throws IOException {
        if (cs != null) cs.close();
        PDPage page = new PDPage(PDRectangle.A4);
        doc.addPage(page);
        cs = new PDPageContentStream(doc, page);
        y = H - M;
    }

    private void ensure(float needed) throws IOException {
        if (y - needed < BOTTOM) newPage();
    }

    private void section(String title) throws IOException {
        ensure(60);                                    // un titre n'est jamais seul en bas de page
        text(M, y, title.toUpperCase(Locale.FRENCH), BOLD, 10.5f, PRIMARY);
        y -= 6;
        line(M, y, W - M, y);
        y -= 16;
    }

    private void empty(String message) throws IOException {
        text(M, y, message, ITALIC, 10, MUTED);
        y -= 22;
    }

    /** Texte sur plusieurs lignes, coupé aux espaces ; les retours à la ligne du texte sont conservés. */
    private void paragraph(String value, PDFont font, float size, Color c) throws IOException {
        for (String raw : value.replace("\r", "").split("\n")) {
            if (raw.isBlank()) { y -= size * 0.7f; continue; }
            for (String l : wrap(raw, font, size, CONTENT)) {
                ensure(size * 1.45f);
                text(M, y, l, font, size, c);
                y -= size * 1.45f;
            }
        }
    }

    private static List<String> wrap(String value, PDFont font, float size, float maxWidth) throws IOException {
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : value.trim().split("\\s+")) {
            String next = cur.isEmpty() ? word : cur + " " + word;
            if (width(next, font, size) > maxWidth && !cur.isEmpty()) {
                lines.add(cur.toString());
                cur = new StringBuilder(word);
            } else {
                cur = new StringBuilder(next);
            }
            while (width(cur.toString(), font, size) > maxWidth && cur.length() > 1) {    // mot plus long que la ligne
                String s = cur.toString();
                int cut = s.length() - 1;
                while (cut > 1 && width(s.substring(0, cut), font, size) > maxWidth) cut--;
                lines.add(s.substring(0, cut));
                cur = new StringBuilder(s.substring(cut));
            }
        }
        if (!cur.isEmpty()) lines.add(cur.toString());
        return lines;
    }

    private static String period(LocalDate start, LocalDate end) {
        String from = start == null ? "" : cap(start.format(MONTH));
        return from + " – " + (end == null ? "aujourd'hui" : cap(end.format(MONTH)));
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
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

    private void rect(float x, float yy, float w, float h, Color c) throws IOException {
        cs.setNonStrokingColor(c);
        cs.addRect(x, yy, w, h);
        cs.fill();
    }

    private void line(float x1, float y1, float x2, float y2) throws IOException {
        cs.setStrokingColor(BORDER);
        cs.setLineWidth(0.7f);
        cs.moveTo(x1, y1);
        cs.lineTo(x2, y2);
        cs.stroke();
    }

    private static float width(String s, PDFont font, float size) throws IOException {
        return font.getStringWidth(safe(s, font)) / 1000 * size;
    }

    private static String fit(String value, PDFont font, float size, float maxWidth) throws IOException {
        String v = safe(value, font);
        if (width(v, font, size) <= maxWidth) return v;
        while (v.length() > 1 && width(v + "…", font, size) > maxWidth) v = v.substring(0, v.length() - 1);
        return v.stripTrailing() + "…";
    }

    /** Helvetica (WinAnsi) couvre les accents français, « · » et les tirets ; le reste devient « ? ». */
    private static String safe(String value, PDFont font) {
        StringBuilder sb = new StringBuilder();
        (value == null ? "" : value).codePoints().forEach(cp -> {
            if (cp == '\t') { sb.append(' '); return; }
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

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static List<String> nonBlank(String... values) {
        List<String> out = new ArrayList<>();
        for (String v : values) if (!blank(v)) out.add(v.trim());
        return out;
    }
}
