package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import platform.entities.Job;
import platform.enums.JobStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface JobRepository extends JpaRepository<Job, Long>, JpaSpecificationExecutor<Job> {
    Optional<Job> findByIdAndCompanyId(Long id, Long companyId);
    List<Job> findByCompanyId(Long companyId);
    long countByCompanyId(Long companyId);
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        update Job j
           set j.status = :closed, j.closedAt = :now, j.updatedAt = :now
         where j.status in :open and j.deadline < :today
        """)
    int closeExpired(@Param("closed") JobStatus closed,
                     @Param("open") Collection<JobStatus> open,
                     @Param("today") LocalDate today,
                     @Param("now") LocalDateTime now);
    @Query("""
        select distinct c.sector from Job j join j.company c
         where j.status = platform.enums.JobStatus.PUBLIEE and j.template = false
           and j.publishedAt <= :now and (j.deadline is null or j.deadline >= :today)
           and c.status = platform.enums.CompanyStatus.VALIDEE and c.sector is not null
         order by c.sector
        """)
    List<String> visibleSectors(@Param("now") LocalDateTime now, @Param("today") LocalDate today);

    @Query("""
        select distinct j.country from Job j join j.company c
         where j.status = platform.enums.JobStatus.PUBLIEE and j.template = false
           and j.publishedAt <= :now and (j.deadline is null or j.deadline >= :today)
           and c.status = platform.enums.CompanyStatus.VALIDEE and j.country is not null
         order by j.country
        """)
    List<String> visibleCountries(@Param("now") LocalDateTime now, @Param("today") LocalDate today);

    @Modifying
    @Query("update Job j set j.viewsCount = j.viewsCount + 1 where j.id = :id")
    void incrementViews(@Param("id") Long id);
}