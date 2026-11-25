package platform.storage;

import java.util.Set;

public enum FileKind {
    PDF("pdf", "application/pdf", "pdf"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx"),
    JPEG("jpg", "image/jpeg", "jpg", "jpeg"),
    PNG("png", "image/png", "png");

    private final String extension;
    private final String mimeType;
    private final Set<String> acceptedExtensions;

    FileKind(String extension, String mimeType, String... acceptedExtensions) {
        this.extension = extension;
        this.mimeType = mimeType;
        this.acceptedExtensions = Set.of(acceptedExtensions);
    }

    public String extension() { return extension; }
    public String mimeType() { return mimeType; }

    public boolean matchesExtension(String ext) {
        return ext != null && acceptedExtensions.contains(ext.toLowerCase());
    }

    public static FileKind fromExtension(String ext) {
        for (FileKind k : values()) {
            if (k.matchesExtension(ext)) return k;
        }
        return null;
    }
}