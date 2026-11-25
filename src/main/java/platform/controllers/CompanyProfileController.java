package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import platform.dto.request.UpdateCompanyRequest;
import platform.dto.response.CompanyProfileResponse;
import platform.exception.ResourceNotFoundException;
import platform.security.CustomUserDetails;
import platform.services.CompanyProfileService;
import platform.services.CompanyProfileService.Slot;
import platform.storage.FileResponses;

@RestController
@RequestMapping("/api/company")
@RequiredArgsConstructor
public class CompanyProfileController {

    private static final String ADMIN = "hasRole('ADMIN_ENTREPRISE')";

    private final CompanyProfileService service;

    @GetMapping("/profile")
    public CompanyProfileResponse get(@AuthenticationPrincipal CustomUserDetails u) {
        return service.get(companyId(u));
    }

    @PutMapping("/profile")
    @PreAuthorize(ADMIN)
    public CompanyProfileResponse update(@AuthenticationPrincipal CustomUserDetails u,
                                         @Valid @RequestBody UpdateCompanyRequest request) {
        return service.update(companyId(u), request);
    }

    // ---------- Logo ----------
    @PutMapping(value = "/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void uploadLogo(@AuthenticationPrincipal CustomUserDetails u, @RequestParam("file") MultipartFile file) {
        service.uploadImage(companyId(u), Slot.LOGO, file);
    }

    @GetMapping("/logo")
    public ResponseEntity<Resource> getLogo(@AuthenticationPrincipal CustomUserDetails u) {
        return FileResponses.of(service.getImage(companyId(u), Slot.LOGO), true);
    }

    @DeleteMapping("/logo")
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteLogo(@AuthenticationPrincipal CustomUserDetails u) {
        service.deleteImage(companyId(u), Slot.LOGO);
    }

    // ---------- Bannière ----------
    @PutMapping(value = "/banner", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void uploadBanner(@AuthenticationPrincipal CustomUserDetails u, @RequestParam("file") MultipartFile file) {
        service.uploadImage(companyId(u), Slot.BANNER, file);
    }

    @GetMapping("/banner")
    public ResponseEntity<Resource> getBanner(@AuthenticationPrincipal CustomUserDetails u) {
        return FileResponses.of(service.getImage(companyId(u), Slot.BANNER), true);
    }

    @DeleteMapping("/banner")
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteBanner(@AuthenticationPrincipal CustomUserDetails u) {
        service.deleteImage(companyId(u), Slot.BANNER);
    }

    private static Long companyId(CustomUserDetails u) {
        Long id = u.getCompanyId();
        if (id == null) {
            throw new ResourceNotFoundException("Aucune entreprise n'est associée à ce compte");
        }
        return id;
    }
}