package platform.dto.response;

import java.util.List;

/** Résultat d'un déplacement groupé : chaque candidature est traitée indépendamment. */
public record BulkMoveResponse(int moved, List<Failure> failures) {
    public record Failure(Long applicationId, String candidateName, String reason) {}
}
