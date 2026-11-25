package platform.storage;

import org.springframework.core.io.Resource;
import org.springframework.http.*;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

public final class FileResponses {

    private FileResponses() {}

    public static ResponseEntity<Resource> of(FileDownload file, boolean inline) {
        ContentDisposition disposition = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(file.filename(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.resource());
    }

    public static ResponseEntity<Resource> ofPublicImage(FileDownload file) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.resource());
    }
}