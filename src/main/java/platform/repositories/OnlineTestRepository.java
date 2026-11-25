package platform.repositories;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import platform.entities.OnlineTest;

import java.util.List;
import java.util.Optional;

public interface OnlineTestRepository extends JpaRepository<OnlineTest, Long> {
    List<OnlineTest> findByCompanyIdOrderByTitleAsc(Long companyId);
    Optional<OnlineTest> findByIdAndCompanyId(Long id, Long companyId);

    /** Verrou du test pendant une modification ; l'envoi à un candidat (7.6) prendra le même verrou. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from OnlineTest t where t.id = :id and t.company.id = :companyId")
    Optional<OnlineTest> lockByIdAndCompanyId(@Param("id") Long id, @Param("companyId") Long companyId);

    /** Nombre de tests contenant chaque question de l'entreprise : lignes [questionId, nombre]. */
    @Query("select q.id, count(distinct t.id) from OnlineTest t join t.questions q "
            + "where t.company.id = :companyId group by q.id")
    List<Object[]> countUsageByQuestion(@Param("companyId") Long companyId);

    @Query("select count(distinct t.id) from OnlineTest t join t.questions q where q.id = :questionId")
    long countByQuestionId(@Param("questionId") Long questionId);
}
