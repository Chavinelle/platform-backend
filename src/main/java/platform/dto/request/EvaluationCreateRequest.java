package platform.dto.request;

/** Nouvelle évaluation : grille (vide = grille par défaut) et entretien facultatif. */
public record EvaluationCreateRequest(Long templateId, Long interviewId) {}
