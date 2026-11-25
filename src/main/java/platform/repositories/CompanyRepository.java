package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.Company;


public interface CompanyRepository extends JpaRepository<Company, Long>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<Company> { }
