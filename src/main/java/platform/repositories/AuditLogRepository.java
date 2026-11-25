package platform.repositories;

import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import platform.entities.AuditLog;

import java.time.LocalDateTime;

/** Journal d'audit : ajout et lecture seulement (pas de save sur une entrée existante, pas de suppression unitaire). */
public interface AuditLogRepository extends Repository<AuditLog, Long>, JpaSpecificationExecutor<AuditLog> {
    AuditLog save(AuditLog entry);

    /** Purge de conservation : seules les entrées de plus de 12 mois peuvent être supprimées (déclencheur en base). */
    @Modifying
    @Query("delete from AuditLog a where a.occurredAt < :before")
    int purgeBefore(@Param("before") LocalDateTime before);

    /**
     * Droit à l'effacement (11.8) : l'e-mail de l'auteur est remplacé par un pseudonyme fixe. C'est la seule
     * modification que le déclencheur accepte (voir V25) ; l'action, la date et l'identifiant restent.
     */
    @Modifying
    @Query("update AuditLog a set a.actorEmail = :pseudonym where a.actorId = :userId and a.actorEmail <> :pseudonym")
    int pseudonymizeActor(@Param("userId") Long userId, @Param("pseudonym") String pseudonym);
}
