package platform.repositories;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import platform.entities.Application;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * Requêtes d'agrégation des tableaux de bord (9.1). Elles renvoient des projections légères
 * (pas d'entités) filtrées sur les offres autorisées et la période ; le regroupement par période et
 * les médianes sont calculés en Java.
 */
public interface RecruitmentStatsRepository extends Repository<Application, Long> {

    /** Candidatures reçues sur la période : [id, jobId, statut, source, stageId (peut être null), appliedAt]. */
    @Query("""
            select a.id, a.job.id, a.status, a.source, s.id, a.appliedAt
            from Application a left join a.stage s
            where a.job.id in :jobIds and a.appliedAt >= :from and a.appliedAt < :to""")
    List<Object[]> applications(@Param("jobIds") Collection<Long> jobIds,
                                @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** Historique de ces candidatures : [applicationId, statut atteint, étape atteinte]. */
    @Query("""
            select h.application.id, h.toStatus, h.toStageName
            from ApplicationHistory h
            where h.application.job.id in :jobIds and h.application.appliedAt >= :from and h.application.appliedAt < :to""")
    List<Object[]> history(@Param("jobIds") Collection<Long> jobIds,
                           @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** Embauches prononcées sur la période (quelle que soit la date de candidature) : [applicationId, appliedAt, hiredAt]. */
    @Query("""
            select h.application.id, h.application.appliedAt, h.createdAt
            from ApplicationHistory h
            where h.toStatus = platform.enums.ApplicationStatus.EMBAUCHEE
              and h.application.job.id in :jobIds and h.createdAt >= :from and h.createdAt < :to
            order by h.createdAt""")
    List<Object[]> hires(@Param("jobIds") Collection<Long> jobIds,
                         @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** Candidatures de la période qui ont eu au moins un entretien non annulé. */
    @Query("""
            select distinct i.application.id
            from Interview i
            where i.status <> platform.enums.InterviewStatus.ANNULE
              and i.application.job.id in :jobIds and i.application.appliedAt >= :from and i.application.appliedAt < :to""")
    List<Long> interviewed(@Param("jobIds") Collection<Long> jobIds,
                           @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
