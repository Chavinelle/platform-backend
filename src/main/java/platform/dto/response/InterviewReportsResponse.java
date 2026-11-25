package platform.dto.response;

import java.util.List;

/**
 * Comptes rendus d'un entretien vus par l'utilisateur.
 * RG10 : tant qu'un participant n'a pas rendu le sien, ceux des autres sont masqués ({@code hiddenCount}).
 */
public record InterviewReportsResponse(
        InterviewReportView mine,
        List<InterviewReportView> others,
        int hiddenCount,
        boolean canWrite) {}
