package platform.repositories;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import platform.entities.Job;

import java.util.List;

/**
 * Valeurs libres saisies dans les données (secteurs, compétences, villes), et leur normalisation (10.4).
 * Agrégations : [valeur exacte telle que saisie, nombre] ; le regroupement par clé (casse et espaces ignorés) est fait en Java.
 * Normalisation : toute valeur dont la clé vaut {@code src} devient {@code target}.
 */
public interface ReferentialDataRepository extends Repository<Job, Long> {

    // ---- agrégations ----
    @Query("select c.sector, count(c) from Company c where c.sector is not null and trim(c.sector) <> '' group by c.sector")
    List<Object[]> sectors();

    @Query("select s.name, count(s) from Skill s group by s.name")
    List<Object[]> candidateSkills();

    @Query("select s, count(j) from Job j join j.skills s group by s")
    List<Object[]> jobSkills();

    @Query("select c.city, count(c) from Company c where c.city is not null and trim(c.city) <> '' group by c.city")
    List<Object[]> companyCities();

    @Query("select j.city, count(j) from Job j where j.city is not null and trim(j.city) <> '' group by j.city")
    List<Object[]> jobCities();

    @Query("select p.city, count(p) from CandidateProfile p where p.city is not null and trim(p.city) <> '' group by p.city")
    List<Object[]> candidateCities();

    @Query("select a.city, count(a) from JobAlert a where a.city is not null and trim(a.city) <> '' group by a.city")
    List<Object[]> alertCities();

    // ---- normalisation ----
    @Modifying
    @Query("update Company c set c.sector = :target where lower(trim(c.sector)) = :src")
    int renameSector(@Param("src") String src, @Param("target") String target);

    @Modifying
    @Query("update Company c set c.city = :target where lower(trim(c.city)) = :src")
    int renameCompanyCity(@Param("src") String src, @Param("target") String target);

    @Modifying
    @Query("update Job j set j.city = :target where lower(trim(j.city)) = :src")
    int renameJobCity(@Param("src") String src, @Param("target") String target);

    @Modifying
    @Query("update CandidateProfile p set p.city = :target where lower(trim(p.city)) = :src")
    int renameCandidateCity(@Param("src") String src, @Param("target") String target);

    @Modifying
    @Query("update JobAlert a set a.city = :target where lower(trim(a.city)) = :src")
    int renameAlertCity(@Param("src") String src, @Param("target") String target);

    /**
     * Compétences d'un candidat : une seule ligne par profil doit survivre (contrainte unique profil + nom).
     * On supprime une variante si le profil a déjà le libellé cible, ou une autre variante plus ancienne.
     */
    @Modifying
    @Query("""
            delete from Skill s where lower(trim(s.name)) = :src and exists (
                select t.id from Skill t where t.profile = s.profile and t.id <> s.id
                  and (t.name = :target or (lower(trim(t.name)) = :src and t.id < s.id)))""")
    int deleteDuplicateCandidateSkills(@Param("src") String src, @Param("target") String target);

    @Modifying
    @Query("update Skill s set s.name = :target where lower(trim(s.name)) = :src")
    int renameCandidateSkill(@Param("src") String src, @Param("target") String target);

    /** Offres dont une compétence a cette clé (collection d'éléments : réécrite en Java). */
    @Query("select distinct j from Job j join j.skills s where lower(trim(s)) = :src")
    List<Job> jobsWithSkill(@Param("src") String src);
}
