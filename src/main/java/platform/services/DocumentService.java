package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import platform.dto.response.DocumentResponse;
import platform.entities.CandidateProfile;
import platform.entities.Document;
import platform.enums.DocumentType;
import platform.exception.BusinessException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.CandidateProfileRepository;
import platform.repositories.DocumentRepository;
import platform.storage.FileDownload;                 // NOUVEAU
import platform.storage.FileKind;
import platform.storage.FileStorageService;
import platform.storage.FileValidator;

import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;


@Service
@RequiredArgsConstructor
public class DocumentService {

    private static final String FOLDER = "documents";
    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final int MAX_DOCUMENTS = 20;
    private static final Set<FileKind> TEXT_KINDS = EnumSet.of(FileKind.PDF, FileKind.DOCX);
    private static final Set<FileKind> ANY_KINDS =
            EnumSet.of(FileKind.PDF, FileKind.DOCX, FileKind.JPEG, FileKind.PNG);

    private final CandidateProfileRepository profileRepository;
    private final DocumentRepository documentRepository;
    private final FileStorageService storage;

    @Transactional(readOnly = true)
    public List<DocumentResponse> list(Long userId) {
        return documentRepository.findByProfileIdOrderByUploadedAtDesc(profile(userId).getId())
                .stream().map(DocumentService::toResponse).toList();
    }

    @Transactional
    public DocumentResponse upload(Long userId, MultipartFile file, DocumentType type) {
        CandidateProfile profile = profile(userId);

        if (documentRepository.countByProfileId(profile.getId()) >= MAX_DOCUMENTS) {
            throw new BusinessException("Nombre maximal de documents atteint (" + MAX_DOCUMENTS + ")");
        }

        Set<FileKind> allowed = (type == DocumentType.CV || type == DocumentType.LETTRE_MOTIVATION)
                ? TEXT_KINDS : ANY_KINDS;
        FileKind kind = FileValidator.validate(file, allowed, MAX_BYTES);

        String storedName = storage.store(file, FOLDER, kind);

        Document doc = new Document();
        doc.setProfile(profile);
        doc.setDocType(type);
        doc.setOriginalName(safeName(file.getOriginalFilename()));
        doc.setStoredName(storedName);
        doc.setContentType(kind.mimeType());          // type détecté, pas celui annoncé par le client
        doc.setSizeBytes(file.getSize());
        // le premier CV envoyé devient le CV par défaut
        doc.setDefaultDocument(type == DocumentType.CV
                && !documentRepository.existsByProfileIdAndDocTypeAndDefaultDocumentTrue(
                profile.getId(), DocumentType.CV));

        try {
            return toResponse(documentRepository.save(doc));
        } catch (RuntimeException e) {
            storage.delete(FOLDER, storedName);        // pas de fichier orphelin si la base refuse
            throw e;
        }
    }

    /**
     * Ajoute aux documents du candidat un PDF généré par la plateforme (ex. CV créé depuis le profil).
     * Mêmes règles qu'un envoi : nombre maximal de documents, premier CV = CV par défaut.
     */
    @Transactional
    public DocumentResponse saveGenerated(Long userId, byte[] pdf, String fileName, DocumentType type) {
        CandidateProfile profile = profile(userId);
        if (documentRepository.countByProfileId(profile.getId()) >= MAX_DOCUMENTS) {
            throw new BusinessException("Nombre maximal de documents atteint (" + MAX_DOCUMENTS
                    + ") : supprimez un document avant d'en ajouter un.");
        }
        String storedName = storage.storeBytes(pdf, FOLDER, FileKind.PDF);
        Document doc = new Document();
        doc.setProfile(profile);
        doc.setDocType(type);
        doc.setOriginalName(safeName(fileName));
        doc.setStoredName(storedName);
        doc.setContentType(FileKind.PDF.mimeType());
        doc.setSizeBytes(pdf.length);
        doc.setDefaultDocument(type == DocumentType.CV
                && !documentRepository.existsByProfileIdAndDocTypeAndDefaultDocumentTrue(profile.getId(), DocumentType.CV));
        try {
            return toResponse(documentRepository.save(doc));
        } catch (RuntimeException e) {
            storage.delete(FOLDER, storedName);
            throw e;
        }
    }

    // ===================== NOUVEAU =====================

    @Transactional(readOnly = true)
    public FileDownload download(Long userId, Long id) {
        Document doc = find(profile(userId).getId(), id);
        return new FileDownload(storage.load(FOLDER, doc.getStoredName()),
                doc.getOriginalName(), doc.getContentType());
    }

    @Transactional
    public void delete(Long userId, Long id) {
        CandidateProfile profile = profile(userId);
        Document doc = find(profile.getId(), id);
        boolean wasDefaultCv = doc.isDefaultDocument();
        String storedName = doc.getStoredName();

        documentRepository.delete(doc);

        // si on supprime le CV par défaut, le CV le plus récent prend le relais
        if (wasDefaultCv) {
            documentRepository
                    .findFirstByProfileIdAndDocTypeOrderByUploadedAtDesc(profile.getId(), DocumentType.CV)
                    .ifPresent(next -> next.setDefaultDocument(true));
        }
        storage.deleteAfterCommit(FOLDER, storedName);
    }

    @Transactional
    public DocumentResponse setDefaultCv(Long userId, Long id) {
        CandidateProfile profile = profile(userId);
        Document target = find(profile.getId(), id);
        if (target.getDocType() != DocumentType.CV) {
            throw new BusinessException("Seul un CV peut être défini comme document par défaut");
        }
        // l'index unique n'autorise qu'un seul CV par défaut : on retire d'abord l'ancien et on écrit en base
        documentRepository.findByProfileIdAndDocType(profile.getId(), DocumentType.CV)
                .forEach(d -> d.setDefaultDocument(false));
        documentRepository.flush();
        target.setDefaultDocument(true);
        return toResponse(target);
    }

    private Document find(Long profileId, Long id) {
        return documentRepository.findByIdAndProfileId(id, profileId)
                .orElseThrow(() -> new ResourceNotFoundException("Document introuvable"));
    }

    private CandidateProfile profile(Long userId) {
        return profileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profil candidat introuvable"));
    }

    /** Nom d'affichage nettoyé : sans chemin, sans caractères de contrôle, longueur limitée. */
    static String safeName(String original) {
        String name = Objects.requireNonNullElse(original, "document").replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("\\p{Cntrl}", "").trim();
        if (name.isEmpty()) name = "document";
        return name.length() > 200 ? name.substring(name.length() - 200) : name;
    }

    private static DocumentResponse toResponse(Document d) {
        return new DocumentResponse(d.getId(), d.getDocType(), d.getOriginalName(), d.getContentType(),
                d.getSizeBytes(), d.isDefaultDocument(), d.getUploadedAt());
    }
}