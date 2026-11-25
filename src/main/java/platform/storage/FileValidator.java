package platform.storage;

import org.springframework.web.multipart.MultipartFile;
import platform.exception.BusinessException;

import java.io.IOException;
import java.io.InputStream;
import java.util.Set;
import java.util.stream.Collectors;

public final class FileValidator {

    private FileValidator() {}

    public static FileKind validate(MultipartFile file, Set<FileKind> allowed, long maxBytes) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("Le fichier est vide");
        }
        if (file.getSize() > maxBytes) {
            throw new BusinessException("Fichier trop volumineux (" + (maxBytes / 1_048_576) + " Mo maximum)");
        }

        FileKind kind = detect(readHeader(file));
        if (kind == null || !allowed.contains(kind)) {
            throw new BusinessException("Type de fichier non autorisé. Formats acceptés : " + describe(allowed));
        }
        if (!kind.matchesExtension(extension(file.getOriginalFilename()))) {
            throw new BusinessException("L'extension du fichier ne correspond pas à son contenu");
        }
        return kind;
    }

    /** Reconnaît le format d'après les premiers octets (signature), pas d'après le nom. */
    private static FileKind detect(byte[] h) {
        if (startsWith(h, 0x25, 0x50, 0x44, 0x46, 0x2D)) return FileKind.PDF;                       // %PDF-
        if (startsWith(h, 0x50, 0x4B, 0x03, 0x04)) return FileKind.DOCX;                            // ZIP (conteneur DOCX)
        if (startsWith(h, 0xFF, 0xD8, 0xFF)) return FileKind.JPEG;
        if (startsWith(h, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) return FileKind.PNG;
        return null;
    }

    private static boolean startsWith(byte[] data, int... prefix) {
        if (data.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) {
            if ((data[i] & 0xFF) != prefix[i]) return false;
        }
        return true;
    }

    private static byte[] readHeader(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            return in.readNBytes(8);
        } catch (IOException e) {
            throw new BusinessException("Impossible de lire le fichier");
        }
    }

    private static String extension(String filename) {
        if (filename == null) return null;
        int dot = filename.lastIndexOf('.');
        return dot < 0 ? null : filename.substring(dot + 1);
    }

    private static String describe(Set<FileKind> kinds) {
        return kinds.stream().map(k -> k.extension().toUpperCase()).sorted().collect(Collectors.joining(", "));
    }
}