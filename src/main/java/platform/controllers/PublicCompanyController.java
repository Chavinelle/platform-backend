package platform.controllers;

import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import platform.dto.response.PublicCompanyProfile;
import platform.services.CompanyProfileService.Slot;
import platform.services.PublicCompanyService;
import platform.storage.FileResponses;

@RestController
@RequestMapping("/api/public/companies")
@RequiredArgsConstructor
public class PublicCompanyController {

    private final PublicCompanyService service;

    @GetMapping("/{id}")
    public PublicCompanyProfile get(@PathVariable Long id) {
        return service.get(id);
    }

    @GetMapping("/{id}/logo")
    public ResponseEntity<Resource> logo(@PathVariable Long id) {
        return FileResponses.ofPublicImage(service.image(id, Slot.LOGO));
    }

    @GetMapping("/{id}/banner")
    public ResponseEntity<Resource> banner(@PathVariable Long id) {
        return FileResponses.ofPublicImage(service.image(id, Slot.BANNER));
    }
}