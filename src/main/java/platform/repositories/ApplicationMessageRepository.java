package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import platform.entities.ApplicationMessage;
import platform.enums.MessageSide;

import java.time.LocalDateTime;
import java.util.List;

public interface ApplicationMessageRepository extends JpaRepository<ApplicationMessage, Long> {
    List<ApplicationMessage> findByApplicationIdOrderByCreatedAtAscIdAsc(Long applicationId);

    /** Messages de l'entreprise non lus par le candidat : [applicationId, nombre]. */
    @Query("select m.application.id, count(m) from ApplicationMessage m where m.application.candidate.id = :profileId "
            + "and m.senderSide = platform.enums.MessageSide.ENTREPRISE and m.readAt is null group by m.application.id")
    List<Object[]> countUnreadForCandidate(@Param("profileId") Long profileId);

    /** Limite anti-abus : messages récents de la candidature. */
    long countByApplicationIdAndCreatedAtAfter(Long applicationId, LocalDateTime after);

    /** Ouvrir le fil marque comme lus les messages écrits par l'autre partie. */
    // pas de clearAutomatically : la candidature déjà chargée doit rester attachée (open-in-view désactivé)
    @Modifying(flushAutomatically = true)
    @Query("update ApplicationMessage m set m.readAt = :now "
            + "where m.application.id = :applicationId and m.senderSide = :side and m.readAt is null")
    int markRead(@Param("applicationId") Long applicationId, @Param("side") MessageSide side, @Param("now") LocalDateTime now);
}
