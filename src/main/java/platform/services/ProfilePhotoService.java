package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import platform.entities.CandidateProfile;
import platform.exception.ResourceNotFoundException;
import platform.repositories.CandidateProfileRepository;
import platform.storage.FileDownload;
import platform.storage.FileKind;
import platform.storage.FileStorageService;
import platform.storage.FileValidator;

import java.util.EnumSet;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ProfilePhotoService {

    private static final String FOLDER = "photos";
    private static final long MAX_BYTES = 2L * 1024 * 1024;
    private static final Set<FileKind> PHOTO_KINDS = EnumSet.of(FileKind.JPEG, FileKind.PNG);

    private final CandidateProfileRepository profileRepository;
    private final FileStorageService storage;

    @Transactional
    public void uploadPhoto(Long userId, MultipartFile file) {
        CandidateProfile profile = profile(userId);
        FileKind kind = FileValidator.validate(file, PHOTO_KINDS, MAX_BYTES);

        String oldName = profile.getPhotoPath();
        profile.setPhotoPath(storage.store(file, FOLDER, kind));
        if (oldName != null) {
            storage.deleteAfterCommit(FOLDER, oldName);
        }
    }

    @Transactional(readOnly = true)
    public FileDownload getPhoto(Long userId) {
        String storedName = profile(userId).getPhotoPath();
        if (storedName == null) {
            throw new ResourceNotFoundException("Aucune photo de profil");
        }
        FileKind kind = FileKind.fromExtension(storedName.substring(storedName.lastIndexOf('.') + 1));
        if (kind == null) {
            throw new ResourceNotFoundException("Aucune photo de profil");
        }
        return new FileDownload(storage.load(FOLDER, storedName), "photo." + kind.extension(), kind.mimeType());
    }

    @Transactional
    public void deletePhoto(Long userId) {
        CandidateProfile profile = profile(userId);
        String storedName = profile.getPhotoPath();
        if (storedName != null) {
            profile.setPhotoPath(null);
            storage.deleteAfterCommit(FOLDER, storedName);
        }
    }

    private CandidateProfile profile(Long userId) {
        return profileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profil candidat introuvable"));
    }
}