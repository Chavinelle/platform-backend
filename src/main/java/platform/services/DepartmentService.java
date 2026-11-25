package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.request.DepartmentRequest;
import platform.dto.response.DepartmentResponse;
import platform.entities.Department;
import platform.exception.ConflictException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.CompanyRepository;
import platform.repositories.DepartmentRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DepartmentService {

    private final DepartmentRepository departmentRepository;
    private final CompanyRepository companyRepository;

    @Transactional(readOnly = true)
    public List<DepartmentResponse> list(Long companyId) {
        return departmentRepository.findByCompanyIdOrderByNameAsc(companyId).stream()
                .map(d -> new DepartmentResponse(d.getId(), d.getName())).toList();
    }

    @Transactional
    public DepartmentResponse create(Long companyId, DepartmentRequest req) {
        String name = req.name().trim();
        if (departmentRepository.existsByCompanyIdAndNameIgnoreCase(companyId, name)) {
            throw new ConflictException("Ce service existe déjà");
        }
        Department d = new Department();
        d.setCompany(companyRepository.getReferenceById(companyId));
        d.setName(name);
        departmentRepository.save(d);
        return new DepartmentResponse(d.getId(), d.getName());
    }

    @Transactional
    public DepartmentResponse update(Long companyId, Long id, DepartmentRequest req) {
        Department d = find(companyId, id);
        String name = req.name().trim();
        if (!d.getName().equalsIgnoreCase(name)
                && departmentRepository.existsByCompanyIdAndNameIgnoreCase(companyId, name)) {
            throw new ConflictException("Ce service existe déjà");
        }
        d.setName(name);
        return new DepartmentResponse(d.getId(), d.getName());
    }

    @Transactional
    public void delete(Long companyId, Long id) {
        departmentRepository.delete(find(companyId, id));   // les offres liées passent à "sans service" (clé étrangère)
    }

    private Department find(Long companyId, Long id) {
        return departmentRepository.findByIdAndCompanyId(id, companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Service introuvable"));
    }
}