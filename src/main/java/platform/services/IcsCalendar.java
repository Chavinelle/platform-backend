package platform.services;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import platform.configs.Branding;

/**
 * Fichier d'agenda iCalendar (RFC 5545) pour Google Agenda, Outlook, Apple Calendar…
 * <p>
 * METHOD:PUBLISH : simple événement à ajouter. Le candidat répond sur la plateforme, pas depuis son agenda
 * (avec METHOD:REQUEST, les boutons « Accepter / Refuser » d'Outlook enverraient une réponse que personne ne lit).
 * Le même UID et une SEQUENCE plus élevée mettent à jour l'événement existant (report, annulation).
 */
public final class IcsCalendar {

    public static final String CONTENT_TYPE = "text/calendar; charset=UTF-8; method=PUBLISH";
    private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");
    private static final int MAX_LINE_OCTETS = 75;

    private IcsCalendar() {}

    /** Données d'un événement ; {@code start} et {@code end} sont exprimés dans {@code zone}. */
    public record Event(String uid, int sequence, LocalDateTime start, LocalDateTime end, ZoneId zone,
                        String summary, String description, String location, String url, boolean cancelled) {}

    public static byte[] build(Event e, Instant now) {
        StringBuilder sb = new StringBuilder();
        line(sb, "BEGIN:VCALENDAR");
        line(sb, "VERSION:2.0");
        line(sb, "PRODID:-//" + Branding.NAME + "//Entretiens//FR");
        line(sb, "CALSCALE:GREGORIAN");
        line(sb, "METHOD:PUBLISH");
        line(sb, "BEGIN:VEVENT");
        line(sb, "UID:" + e.uid());
        line(sb, "SEQUENCE:" + e.sequence());
        line(sb, "DTSTAMP:" + UTC.format(now.atOffset(ZoneOffset.UTC)));
        // en UTC : chaque agenda affiche l'heure dans le fuseau de son utilisateur
        line(sb, "DTSTART:" + utc(e.start(), e.zone()));
        line(sb, "DTEND:" + utc(e.end(), e.zone()));
        line(sb, "SUMMARY:" + text(e.summary()));
        if (e.description() != null) line(sb, "DESCRIPTION:" + text(e.description()));
        if (e.location() != null) line(sb, "LOCATION:" + text(e.location()));
        if (e.url() != null) line(sb, "URL:" + e.url());
        line(sb, "STATUS:" + (e.cancelled() ? "CANCELLED" : "CONFIRMED"));
        line(sb, "TRANSP:OPAQUE");
        line(sb, "END:VEVENT");
        line(sb, "END:VCALENDAR");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String utc(LocalDateTime t, ZoneId zone) {
        return UTC.format(t.atZone(zone).withZoneSameInstant(ZoneOffset.UTC));
    }

    /** Échappement des caractères spéciaux d'un texte (RFC 5545, 3.3.11). */
    static String text(String s) {
        return s.replace("\\", "\\\\")
                .replace(";", "\\;")
                .replace(",", "\\,")
                .replace("\r\n", "\\n")
                .replace("\n", "\\n")
                .replace("\r", "\\n");
    }

    /** Lignes de 75 octets maximum, suite précédée d'une espace, fin de ligne CRLF (RFC 5545, 3.1). */
    private static void line(StringBuilder sb, String content) {
        int octets = 0;
        int i = 0;
        while (i < content.length()) {
            int cp = content.codePointAt(i);
            int size = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8).length;
            if (octets + size > MAX_LINE_OCTETS) {
                sb.append("\r\n ");
                octets = 1;                          // l'espace de continuation compte
            }
            sb.appendCodePoint(cp);
            octets += size;
            i += Character.charCount(cp);
        }
        sb.append("\r\n");
    }
}
