package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import platform.entities.ReferentialItem;
import platform.enums.ReferentialKind;

import java.util.List;
import java.util.Optional;

public interface ReferentialItemRepository extends JpaRepository<ReferentialItem, Long> {
    List<ReferentialItem> findByKindOrderByLabelAsc(ReferentialKind kind);
    List<ReferentialItem> findByKindAndArchivedFalseOrderByLabelAsc(ReferentialKind kind);
    Optional<ReferentialItem> findByIdAndKind(Long id, ReferentialKind kind);

    @Query("select r from ReferentialItem r where r.kind = :kind and lower(r.label) = lower(:label)")
    Optional<ReferentialItem> findByKindAndLabelIgnoreCase(@Param("kind") ReferentialKind kind, @Param("label") String label);
}
