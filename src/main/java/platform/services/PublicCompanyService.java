package platform.services;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.response.PublicCompanyProfile;
import platform.entities.Company;
import platform.entities.Job;
import platform.enums.CompanyStatus;
import platform.exception.ResourceNotFoundException;
import platform.repositories.CompanyRepository;
import platform.repositories.JobRepository;
import platform.storage.FileDownload;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PublicCompanyService {

    private final CompanyRepository companyRepository;
    private final JobRepository jobRepository;
    private final CompanyProfileService companyProfileService;
    private final AppClock clock;

    @Transactional(readOnly = true)
    public PublicCompanyProfile get(Long id) {
        Company c = findValidated(id);

        long active = jobRepository.count((root, query, cb) -> {
            Join<Job, Company> company = root.join("company");
            List<Predicate> p = new ArrayList<>(
                    PublicJobVisibility.predicates(root, company, cb, clock.now(), clock.today()));
            p.add(cb.equal(company.get("id"), id));
            return cb.and(p.toArray(new Predicate[0]));
        });

        return new PublicCompanyProfile(c.getId(), c.getName(), c.getSector(), c.getSize(), c.getCountry(),
                c.getCity(), c.getWebsite(), c.getDescription(), c.getCoreValues(),
                c.getLinkedinUrl(), c.getFacebookUrl(), c.getXUrl(),
                c.getLogoPath() != null, c.getBannerPath() != null, active);
    }

    @Transactional(readOnly = true)
    public FileDownload image(Long id, CompanyProfileService.Slot slot) {
        findValidated(id);
        return companyProfileService.getImage(id, slot);
    }

    private Company findValidated(Long id) {
        return companyRepository.findById(id)
                .filter(c -> c.getStatus() == CompanyStatus.VALIDEE)
                .orElseThrow(() -> new ResourceNotFoundException("Entreprise introuvable"));
    }
}