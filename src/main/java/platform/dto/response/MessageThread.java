package platform.dto.response;

import platform.enums.MessageSide;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Fil de messages d'une candidature. {@code canWrite} : l'utilisateur peut écrire (pas un manager,
 * candidature ni retirée ni rejetée). {@code closedReason} : pourquoi il ne peut plus écrire, sinon null.
 */
public record MessageThread(List<Message> messages, boolean canWrite, String closedReason) {

    /**
     * {@code authorName} : côté entreprise, le membre qui a écrit (vu par l'équipe) ou le nom de
     * l'entreprise (vu par le candidat). {@code read} : lu par l'autre partie.
     */
    public record Message(Long id, MessageSide side, String authorName, String body, boolean mine, boolean read,
                          LocalDateTime createdAt) {}
}
