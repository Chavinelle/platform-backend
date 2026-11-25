package platform.dto.response;

import java.util.List;

/** Compte rendu d'un envoi groupé : messages déposés et candidats ignorés (avec la raison). */
public record BulkMessageResponse(int sent, List<BulkMoveResponse.Failure> failures) {}
