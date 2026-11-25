package platform.dto.response;

import java.time.LocalDateTime;
import java.util.List;

/**
 * {@code used} : déjà utilisée par au moins une évaluation (ses critères ne changent plus, voir le service).
 * {@code newVersion} : renvoyé après une modification qui a créé une nouvelle version de la grille.
 */
public record EvaluationTemplateResponse(
        Long id, String name, String description, boolean defaultTemplate, boolean archived, boolean used,
        List<CriterionResponse> criteria, LocalDateTime createdAt, LocalDateTime updatedAt, boolean newVersion) {}
