package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import platform.entities.Interview;
import platform.enums.InterviewStatus;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InterviewRepository extends JpaRepository<Interview, Long> {

    List<Interview> findByApplicationIdOrderByStartsAtAsc(Long applicationId);

    Optional<Interview> findByIdAndApplicationJobCompanyId(Long id, Long companyId);

    Optional<Interview> findByIdAndApplicationId(Long id, Long applicationId);

    // ---- agenda (6.6) : entretiens qui chevauchent la période [from, to[ ----

    @Query("""
            select i from Interview i
            join fetch i.application a join fetch a.job j join fetch a.candidate c
            where j.company.id = :companyId
              and i.startsAt < :to and i.endsAt > :from
            order by i.startsAt""")
    List<Interview> findForCompany(@Param("companyId") Long companyId,
                                   @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("""
            select i from Interview i
            join fetch i.application a join fetch a.job j join fetch a.candidate c
            where j.company.id = :companyId
              and i.startsAt < :to and i.endsAt > :from
              and exists (select p.id from Interview i2 join i2.participants p where i2.id = i.id and p.id = :memberId)
            order by i.startsAt""")
    List<Interview> findForMember(@Param("companyId") Long companyId, @Param("memberId") Long memberId,
                                  @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("""
            select i from Interview i
            join fetch i.application a join fetch a.job j join fetch j.company
            where a.candidate.id = :profileId
              and i.startsAt < :to and i.endsAt > :from
            order by i.startsAt""")
    List<Interview> findForCandidate(@Param("profileId") Long profileId,
                                     @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    // ---- rappels (6.7) ----

    /** Entretiens actifs dont le début est dans ]after, until] et dont le rappel 24 h n'est pas parti. */
    @Query("""
            select i from Interview i
            join fetch i.application a join fetch a.job j join fetch j.company join fetch a.candidate c join fetch c.user
            where i.status in :statuses and i.reminder24hSentAt is null
              and i.startsAt > :after and i.startsAt <= :until""")
    List<Interview> findDue24h(@Param("statuses") Collection<InterviewStatus> statuses,
                               @Param("after") LocalDateTime after, @Param("until") LocalDateTime until);

    /** Idem pour le rappel 1 h. */
    @Query("""
            select i from Interview i
            join fetch i.application a join fetch a.job j join fetch j.company join fetch a.candidate c join fetch c.user
            where i.status in :statuses and i.reminder1hSentAt is null
              and i.startsAt > :after and i.startsAt <= :until""")
    List<Interview> findDue1h(@Param("statuses") Collection<InterviewStatus> statuses,
                              @Param("after") LocalDateTime after, @Param("until") LocalDateTime until);

    /**
     * Réserve l'envoi : 1 si ce rappel n'était pas encore parti, 0 sinon (déjà envoyé par une autre exécution).
     * Ne touche ni à la version ni à updated_at : ce n'est pas une modification de l'entretien.
     * En JPQL (et non en SQL natif) : Hibernate préfixe le schéma, que le search_path de la connexion ne contient pas.
     */
    @Modifying
    @Query("update Interview i set i.reminder24hSentAt = :now where i.id = :id and i.reminder24hSentAt is null")
    int claim24h(@Param("id") Long id, @Param("now") LocalDateTime now);

    @Modifying
    @Query("""
            update Interview i set i.reminder1hSentAt = :now,
                   i.reminder24hSentAt = coalesce(i.reminder24hSentAt, :now)
            where i.id = :id and i.reminder1hSentAt is null""")
    int claim1h(@Param("id") Long id, @Param("now") LocalDateTime now);

    /**
     * RG9 : entretiens actifs d'un des participants qui chevauchent le créneau [start, end[.
     * {@code excludeId} : l'entretien en cours de modification (0 à la création).
     */
    @Query("""
            select distinct i from Interview i join i.participants p
            where p.id in :userIds
              and i.status in :statuses
              and i.startsAt < :end and i.endsAt > :start
              and i.id <> :excludeId
            order by i.startsAt""")
    List<Interview> findConflicts(@Param("userIds") Collection<Long> userIds,
                                  @Param("start") LocalDateTime start,
                                  @Param("end") LocalDateTime end,
                                  @Param("statuses") Collection<InterviewStatus> statuses,
                                  @Param("excludeId") Long excludeId);
}
