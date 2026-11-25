package platform.repositories;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import platform.entities.User;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<User> {
    boolean existsByEmailIgnoreCase(String email);
    Optional<User> findByEmailIgnoreCase(String email);

    /** Chargement pour l'authentification : l'entreprise est lue en même temps (son statut décide de l'accès). */
    @Query("select u from User u left join fetch u.company where lower(u.email) = lower(:email)")
    Optional<User> findForAuthentication(@org.springframework.data.repository.query.Param("email") String email);
    List<User> findByCompanyIdOrderByCreatedAtAsc(Long companyId);
    long countByRoleName(String roleName);
    long countByRoleNameAndStatus(String roleName, platform.enums.UserStatus status);
    long countByCompanyId(Long companyId);
    Optional<User> findByIdAndCompanyId(Long id, Long companyId);

    /** Verrou (SELECT … FOR UPDATE), toujours dans le même ordre pour éviter les interblocages. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id in :ids order by u.id")
    List<User> lockByIds(@Param("ids") Collection<Long> ids);
}
