package platform.dto.response;

import platform.enums.ApplicationSource;
import platform.enums.ApplicationStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * {@code score} : score global des évaluations (sur 100). {@code scoreHidden} : masqué par RG10,
 * tant que le membre doit encore soumettre sa propre évaluation de ce candidat.
 */
public record RecruiterApplicationItem(
        Long id, Long candidateId, String candidateName, String headline,
        String city, String country, List<String> skills,
        ApplicationStatus status, Long stageId, String stageName, String stageColor,
        ApplicationSource source, boolean knockoutFlagged,
        Integer rating, List<String> tags,
        LocalDateTime appliedAt, LocalDateTime updatedAt,
        ApplicationDocumentView cv, BigDecimal score, boolean scoreHidden) {}
