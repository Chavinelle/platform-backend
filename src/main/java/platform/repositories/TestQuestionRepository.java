package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import platform.entities.TestQuestion;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TestQuestionRepository extends JpaRepository<TestQuestion, Long> {
    List<TestQuestion> findByCompanyIdAndArchivedFalseOrderByCreatedAtDesc(Long companyId);
    List<TestQuestion> findByCompanyIdOrderByCreatedAtDesc(Long companyId);
    Optional<TestQuestion> findByIdAndCompanyId(Long id, Long companyId);
    List<TestQuestion> findByIdInAndCompanyId(Collection<Long> ids, Long companyId);

    @Query("select distinct q.category from TestQuestion q where q.company.id = :companyId "
            + "and q.category is not null and q.archived = false order by q.category")
    List<String> findCategories(@Param("companyId") Long companyId);
}
