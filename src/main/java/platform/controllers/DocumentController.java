package platform.controllers;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import platform.dto.response.DocumentResponse;
import platform.enums.DocumentType;
import platform.security.CustomUserDetails;
import platform.services.DocumentService;
import platform.services.ProfilePhotoService;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import platform.storage.FileDownload;
import java.nio.charset.StandardCharsets;

import java.util.List;

@RestController
@RequestMapping("/api/candidate")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documentService;
    private final ProfilePhotoService photoService;

    @GetMapping("/documents")
    public List<DocumentResponse> list(@AuthenticationPrincipal CustomUserDetails u) {
        return documentService.list(u.getId());
    }

    @PostMapping(value = "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentResponse upload(@AuthenticationPrincipal CustomUserDetails u,
                                   @RequestParam("file") MultipartFile file,
                                   @RequestParam("type") DocumentType type) {
        return documentService.upload(u.getId(), file, type);
    }

    @PutMapping(value = "/profile/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void uploadPhoto(@AuthenticationPrincipal CustomUserDetails u,
                            @RequestParam("file") MultipartFile file) {
        photoService.uploadPhoto(u.getId(), file);
    }

    @GetMapping("/documents/{id}/download")
    public ResponseEntity<Resource> download(@AuthenticationPrincipal CustomUserDetails u,
                                             @PathVariable Long id,
                                             @RequestParam(defaultValue = "false") boolean inline) {
        return fileResponse(documentService.download(u.getId(), id), inline);
    }

    @DeleteMapping("/documents/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        documentService.delete(u.getId(), id);
    }

    @PutMapping("/documents/{id}/default")
    public DocumentResponse setDefault(@AuthenticationPrincipal CustomUserDetails u, @PathVariable Long id) {
        return documentService.setDefaultCv(u.getId(), id);
    }

    @GetMapping("/profile/photo")
    public ResponseEntity<Resource> getPhoto(@AuthenticationPrincipal CustomUserDetails u) {
        return fileResponse(photoService.getPhoto(u.getId()), true);
    }

    @DeleteMapping("/profile/photo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePhoto(@AuthenticationPrincipal CustomUserDetails u) {
        photoService.deletePhoto(u.getId());
    }

    private static ResponseEntity<Resource> fileResponse(FileDownload file, boolean inline) {
        ContentDisposition disposition = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(file.filename(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(org.springframework.http.MediaType.parseMediaType(file.contentType()))
                .body(file.resource());
    }
}