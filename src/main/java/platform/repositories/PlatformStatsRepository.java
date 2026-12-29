package platform.repositories;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import platform.entities.User;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Requêtes d'agrégation des statistiques globales (M11) : uniquement des nombres et des dates,
 * jamais d'entité ni de donnée personnelle. Le regroupement par période est fait en Java.
 */
public interface PlatformStatsRepository extends Repository<User, Long> {

    /**
     * Comptes actuels : [nom du rôle, statut, e-mail confirmé, nombre]
     * (hors super administrateurs et comptes effacés).
     */
    @Query("""
            select r.name, u.status, u.emailVerified, count(u) from User u join u.role r
            where u.erasedAt is null and r.name <> 'SUPER_ADMIN'
            group by r.name, u.status, u.emailVerified""")
    List<Object[]> accountsByRoleAndStatus();

    /** Inscriptions de la période : [nom du rôle, date de création]. */
    @Query("""
            select r.name, u.createdAt from User u join u.role r
            where u.erasedAt is null and r.name <> 'SUPER_ADMIN' and u.createdAt >= :from and u.createdAt < :to""")
    List<Object[]> signups(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** Entreprises par statut : [statut, nombre]. */
    @Query("select c.status, count(c) from Company c group by c.status")
    List<Object[]> companiesByStatus();

    @Query("select count(c) from Company c where c.createdAt >= :from and c.createdAt < :to")
    long newCompanies(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** Offres par statut, hors modèles : [statut, nombre]. */
    @Query("select j.status, count(j) from Job j where j.template = false group by j.status")
    List<Object[]> jobsByStatus();

    @Query("select count(j) from Job j where j.template = false and j.publishedAt >= :from and j.publishedAt < :to")
    long publishedJobs(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /**
     * Offres en ligne par secteur de l'entreprise : [secteur (peut être null), nombre]. « En ligne » a le même sens
     * que pour les visiteurs ({@link platform.services.PublicJobVisibility}) : publiée, date de publication atteinte,
     * date limite non dépassée, entreprise validée et offre non retirée par la modération.
     */
    @Query("""
            select c.sector, count(j) from Job j join j.company c
            where j.template = false and j.status = platform.enums.JobStatus.PUBLIEE
              and j.publishedAt <= :now and (j.deadline is null or j.deadline >= :today)
              and c.status = platform.enums.CompanyStatus.VALIDEE and j.moderatedAt is null
            group by c.sector""")
    List<Object[]> onlineBySector(@Param("now") LocalDateTime now, @Param("today") LocalDate today);

    /** Candidatures reçues sur la période : [statut actuel, date de candidature]. */
    @Query("select a.status, a.appliedAt from Application a where a.appliedAt >= :from and a.appliedAt < :to")
    List<Object[]> applications(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** Candidatures dont l'embauche a été prononcée sur la période (chacune comptée une fois). */
    @Query("""
            select count(distinct h.application.id) from ApplicationHistory h
            where h.toStatus = platform.enums.ApplicationStatus.EMBAUCHEE and h.createdAt >= :from and h.createdAt < :to""")
    long hires(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("select count(r) from JobReport r where r.createdAt >= :from and r.createdAt < :to")
    long reportsReceived(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("select count(r) from JobReport r where r.status = platform.enums.JobReportStatus.OUVERT")
    long openReports();
}
