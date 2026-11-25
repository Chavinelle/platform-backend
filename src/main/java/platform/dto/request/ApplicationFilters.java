package platform.dto.request;

import platform.enums.ApplicationStatus;
import platform.enums.RecruiterApplicationSort;

/** Critères de recherche des candidatures d'une offre : partagés par la liste et l'export. */
public record ApplicationFilters(
        String q, ApplicationStatus status, Long stageId, Boolean knockout,
        Integer minRating, String tag, RecruiterApplicationSort sort) {}
