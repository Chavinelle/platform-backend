package platform.dto.response;

import java.util.List;

/** Tableau Kanban d'une offre : les colonnes (étapes) et toutes les cartes (candidatures). */
public record JobBoardResponse(
        Long jobId, String jobTitle, boolean canManage,
        List<StageResponse> stages,
        List<RecruiterApplicationItem> cards,
        long total, boolean truncated) {}
