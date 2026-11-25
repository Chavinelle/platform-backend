package platform.storage;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import platform.exception.ResourceNotFoundException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

@Slf4j
@Service
public class FileStorageService {

    private final Path root;

    public FileStorageService(@Value("${platform.storage.upload-dir:./uploads}") String uploadDir) {
        this.root = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    @PostConstruct
    void init() throws IOException {
        Files.createDirectories(root.resolve("documents"));
        Files.createDirectories(root.resolve("photos"));
        log.info("Dossier de stockage des fichiers : {}", root);
    }

    /** Enregistre le fichier sous un nom aléatoire et renvoie ce nom. */
    public String store(MultipartFile file, String folder, FileKind kind) {
        String storedName = UUID.randomUUID() + "." + kind.extension();
        Path target = root.resolve(folder).resolve(storedName).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalStateException("Chemin de stockage invalide");
        }
        try (InputStream in = file.getInputStream()) {
            Files.createDirectories(target.getParent());
            Files.copy(in, target);
        } catch (IOException e) {
            throw new IllegalStateException("Échec de l'enregistrement du fichier", e);
        }
        return storedName;
    }

    /** Enregistre un contenu généré (ex. CV des données de démonstration) ; renvoie le nom aléatoire attribué. */
    public String storeBytes(byte[] content, String folder, FileKind kind) {
        String storedName = UUID.randomUUID() + "." + kind.extension();
        Path target = root.resolve(folder).resolve(storedName).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalStateException("Chemin de stockage invalide");
        }
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content);
        } catch (IOException e) {
            throw new IllegalStateException("Échec de l'enregistrement du fichier", e);
        }
        return storedName;
    }

    public void delete(String folder, String storedName) {
        try {
            Files.deleteIfExists(root.resolve(folder).resolve(storedName).normalize());
        } catch (IOException e) {
            log.warn("Impossible de supprimer le fichier {}/{}", folder, storedName, e);
        }
    }

    public Resource load(String folder, String storedName) {
        Path file = root.resolve(folder).resolve(storedName).normalize();
        if (!file.startsWith(root) || !Files.isReadable(file)) {
            throw new ResourceNotFoundException("Fichier introuvable");
        }
        return new FileSystemResource(file);
    }

    /** Supprime le fichier une fois la transaction validée (ou tout de suite s'il n'y a pas de transaction). */
    public void deleteAfterCommit(String folder, String storedName) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    delete(folder, storedName);
                }
            });
        } else {
            delete(folder, storedName);
        }
    }

    /** Copie un fichier d'un dossier de stockage à un autre, sous un nouveau nom aléatoire. */
    public String copy(String fromFolder, String storedName, String toFolder) {
        Path source = root.resolve(fromFolder).resolve(storedName).normalize();
        if (!source.startsWith(root) || !Files.isReadable(source)) {
            throw new ResourceNotFoundException("Fichier introuvable");
        }
        String extension = storedName.substring(storedName.lastIndexOf('.') + 1);
        String newName = UUID.randomUUID() + "." + extension;
        Path target = root.resolve(toFolder).resolve(newName).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalStateException("Chemin de stockage invalide");
        }
        try {
            Files.createDirectories(target.getParent());
            Files.copy(source, target);
        } catch (IOException e) {
            throw new IllegalStateException("Échec de la copie du fichier", e);
        }
        return newName;
    }

    /** Supprime le fichier si la transaction en cours est annulée : pas de fichier orphelin. */
    public void deleteIfNotCommitted(String folder, String storedName) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    delete(folder, storedName);
                }
            }
        });
    }


}