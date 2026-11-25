package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.ReferentialLabelRequest;
import platform.dto.request.ReferentialMergeRequest;
import platform.dto.response.ReferentialView;
import platform.enums.ReferentialKind;
import platform.services.ReferentialService;

import java.util.List;

/** Référentiels : suggestions publiques, gestion par le super administrateur (/api/admin réservé à SUPER_ADMIN). */
@RestController
@RequiredArgsConstructor
public class ReferentialController {

    private final ReferentialService service;

    /** Libellés actifs, pour les suggestions des formulaires. */
    @GetMapping("/api/public/referentials/{kind}")
    public List<String> suggestions(@PathVariable ReferentialKind kind) {
        return service.suggestions(kind);
    }

    @GetMapping("/api/admin/referentials/{kind}")
    public ReferentialView view(@PathVariable ReferentialKind kind) {
        return service.view(kind);
    }

    @PostMapping("/api/admin/referentials/{kind}")
    public ReferentialView create(@PathVariable ReferentialKind kind, @Valid @RequestBody ReferentialLabelRequest request) {
        return service.create(kind, request.label());
    }

    @PutMapping("/api/admin/referentials/{kind}/{id}")
    public ReferentialView rename(@PathVariable ReferentialKind kind, @PathVariable Long id,
                                  @Valid @RequestBody ReferentialLabelRequest request) {
        return service.rename(kind, id, request.label());
    }

    @PostMapping("/api/admin/referentials/{kind}/{id}/archive")
    public ReferentialView archive(@PathVariable ReferentialKind kind, @PathVariable Long id) {
        return service.setArchived(kind, id, true);
    }

    @PostMapping("/api/admin/referentials/{kind}/{id}/restore")
    public ReferentialView restore(@PathVariable ReferentialKind kind, @PathVariable Long id) {
        return service.setArchived(kind, id, false);
    }

    @PostMapping("/api/admin/referentials/{kind}/merge")
    public ReferentialView merge(@PathVariable ReferentialKind kind, @Valid @RequestBody ReferentialMergeRequest request) {
        return service.merge(kind, request);
    }
}
