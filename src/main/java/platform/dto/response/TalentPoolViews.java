package platform.dto.response;

import java.time.LocalDateTime;
import java.util.List;

/** Vues du vivier de talents (10.6). */
public final class TalentPoolViews {

    private TalentPoolViews() {}

    /** Candidat du vivier vu par l'entreprise ({@code note} : interne, jamais montrée au candidat). */
    public record Item(Long entryId, Long candidateId, String candidateName, String headline, String city,
                       List<String> skills, List<String> tags, String note, LocalDateTime addedAt,
                       LocalDateTime expiresAt, String addedByName, List<ListRef> lists, boolean created) {}

    public record ListRef(Long id, String name) {}

    public record TalentListView(Long id, String name, int size) {}

    /** Vivier vu par le candidat : quelle entreprise le conserve, et jusqu'à quand. */
    public record CandidatePool(Long entryId, String companyName, LocalDateTime addedAt, LocalDateTime expiresAt) {}
}
