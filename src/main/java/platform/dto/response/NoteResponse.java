package platform.dto.response;

import java.time.LocalDateTime;
import java.util.List;

/** {@code mine} : l'utilisateur connecté en est l'auteur et peut la modifier ou la supprimer. */
public record NoteResponse(Long id, String authorName, String content,
                           LocalDateTime createdAt, LocalDateTime updatedAt, boolean edited, boolean mine,
                           List<PersonRef> mentions) {}
