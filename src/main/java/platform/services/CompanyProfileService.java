package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import platform.dto.request.UpdateCompanyRequest;
import platform.dto.response.CompanyProfileResponse;
import platform.entities.Company;
import platform.exception.ResourceNotFoundException;
import platform.repositories.CompanyRepository;
import platform.storage.FileDownload;
import platform.storage.FileKind;
import platform.storage.FileStorageService;
import platform.storage.FileValidator;

import java.util.EnumSet;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CompanyProfileService {

    public enum Slot {
        LOGO("logos", 2L * 1024 * 1024),
        BANNER("banners", 4L * 1024 * 1024);

        final String folder;
        final long maxBytes;

        Slot(String folder, long maxBytes) {
            this.folder = folder;
            this.maxBytes = maxBytes;
        }
    }

    private static final Set<FileKind> IMAGE_KINDS = EnumSet.of(FileKind.JPEG, FileKind.PNG);

    private final CompanyRepository companyRepository;
    private final FileStorageService storage;

    @Transactional(readOnly = true)
    public CompanyProfileResponse get(Long companyId) {
        return toResponse(find(companyId));
    }

    @Transactional
    public CompanyProfileResponse update(Long companyId, UpdateCompanyRequest req) {
        Company c = find(companyId);
        c.setName(req.name().trim());
        c.setSector(clean(req.sector()));
        c.setSize(clean(req.size()));
        c.setCountry(clean(req.country()));
        c.setCity(clean(req.city()));
        c.setWebsite(clean(req.website()));
        c.setDescription(clean(req.description()));
        c.setCoreValues(clean(req.coreValues()));
        c.setLinkedinUrl(clean(req.linkedinUrl()));
        c.setFacebookUrl(clean(req.facebookUrl()));
        c.setXUrl(clean(req.xUrl()));
        return toResponse(c);
    }

    // ---------------- Logo et bannière ----------------

    @Transactional
    public void uploadImage(Long companyId, Slot slot, MultipartFile file) {
        Company c = find(companyId);
        FileKind kind = FileValidator.validate(file, IMAGE_KINDS, slot.maxBytes);

        String oldName = pathOf(c, slot);
        setPath(c, slot, storage.store(file, slot.folder, kind));
        if (oldName != null) {
            storage.deleteAfterCommit(slot.folder, oldName);
        }
    }

    @Transactional(readOnly = true)
    public FileDownload getImage(Long companyId, Slot slot) {
        String storedName = pathOf(find(companyId), slot);
        FileKind kind = storedName == null ? null
                : FileKind.fromExtension(storedName.substring(storedName.lastIndexOf('.') + 1));
        if (kind == null) {
            throw new ResourceNotFoundException(slot == Slot.LOGO ? "Aucun logo" : "Aucune bannière");
        }
        return new FileDownload(storage.load(slot.folder, storedName),
                slot.name().toLowerCase() + "." + kind.extension(), kind.mimeType());
    }

    @Transactional
    public void deleteImage(Long companyId, Slot slot) {
        Company c = find(companyId);
        String storedName = pathOf(c, slot);
        if (storedName != null) {
            setPath(c, slot, null);
            storage.deleteAfterCommit(slot.folder, storedName);
        }
    }

    // ---------------- Outils ----------------

    private Company find(Long companyId) {
        return companyRepository.findById(companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Entreprise introuvable"));
    }

    private static String pathOf(Company c, Slot slot) {
        return slot == Slot.LOGO ? c.getLogoPath() : c.getBannerPath();
    }

    private static void setPath(Company c, Slot slot, String value) {
        if (slot == Slot.LOGO) c.setLogoPath(value);
        else c.setBannerPath(value);
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static CompanyProfileResponse toResponse(Company c) {
        return new CompanyProfileResponse(
                c.getId(), c.getName(), c.getSector(), c.getSize(), c.getCountry(), c.getCity(),
                c.getWebsite(), c.getDescription(), c.getCoreValues(),
                c.getLinkedinUrl(), c.getFacebookUrl(), c.getXUrl(),
                c.getStatus(), c.getLogoPath() != null, c.getBannerPath() != null);
    }
}