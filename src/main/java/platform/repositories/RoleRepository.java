package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.Role;

import java.util.Optional;

public interface RoleRepository extends JpaRepository<Role, Short> {
    Optional<Role> findByName(String name);
}