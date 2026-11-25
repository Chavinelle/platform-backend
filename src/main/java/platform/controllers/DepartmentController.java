package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.DepartmentRequest;
import platform.dto.response.DepartmentResponse;
import platform.security.Actor;
import platform.security.CustomUserDetails;
import platform.services.DepartmentService;

import java.util.List;

@RestController
@RequestMapping("/api/company/departments")
@RequiredArgsConstructor
public class DepartmentController {

    private static final String ADMIN = "hasRole('ADMIN_ENTREPRISE')";

    private final DepartmentService service;

    @GetMapping
    public List<DepartmentResponse> list(@AuthenticationPrincipal CustomUserDetails u) {
        return service.list(Actor.of(u).companyId());
    }

    @PostMapping
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.CREATED)
    public DepartmentResponse create(@AuthenticationPrincipal CustomUserDetails u,
                                     @Valid @RequestBody DepartmentRequest request) {
        return service.create(Actor.of(u).companyId(), request);
    }

    @PutMapping("/{id}")
    @PreAuthorize(ADMIN)
    public DepartmentResponse update(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id,
                                     @Valid @RequestBody DepartmentRequest request) {
        return service.update(Actor.of(u).companyId(), id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        service.delete(Actor.of(u).companyId(), id);
    }
}