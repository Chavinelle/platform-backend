package platform.configs;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import platform.entities.User;
import platform.enums.UserStatus;
import platform.repositories.RoleRepository;
import platform.repositories.UserRepository;

/**
 * Création du premier super administrateur au démarrage, à partir de variables d'environnement
 * ({@code SUPERADMIN_EMAIL}, {@code SUPERADMIN_PASSWORD}). Aucun mot de passe n'est écrit dans le code.
 * <ul>
 *   <li>Rien n'est fait si les variables sont absentes ou si un super administrateur existe déjà.</li>
 *   <li>Mot de passe : 12 caractères minimum, avec lettres et chiffres.</li>
 *   <li>Une fois le compte créé, les variables peuvent (et devraient) être retirées.</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SuperAdminBootstrap implements ApplicationRunner {

    static final String ROLE = "SUPER_ADMIN";

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final platform.services.AuditService audit;

    @Value("${platform.superadmin.email:}")
    private String email;

    @Value("${platform.superadmin.password:}")
    private String password;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.countByRoleName(ROLE) > 0) return;
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            log.warn("Aucun super administrateur : définissez SUPERADMIN_EMAIL et SUPERADMIN_PASSWORD pour en créer un au démarrage.");
            return;
        }
        // une valeur copiée d'un fichier Windows peut finir par \r\n : jamais voulu dans un mot de passe
        password = password.replaceAll("[\\r\\n]+$", "");
        if (password.length() < 12 || !java.util.regex.Pattern.compile("[A-Za-z]").matcher(password).find()
                || !java.util.regex.Pattern.compile("\\d").matcher(password).find()) {
            log.error("SUPERADMIN_PASSWORD trop faible (12 caractères minimum, lettres et chiffres) : super administrateur non créé.");
            return;
        }
        String mail = email.trim().toLowerCase();
        if (userRepository.findByEmailIgnoreCase(mail).isPresent()) {
            log.error("SUPERADMIN_EMAIL correspond déjà à un compte existant : super administrateur non créé.");
            return;
        }
        User admin = new User();
        admin.setEmail(mail);
        admin.setFirstName("Super");
        admin.setLastName("Administrateur");
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setRole(roleRepository.findByName(ROLE).orElseThrow(() -> new IllegalStateException("Rôle introuvable : " + ROLE)));
        admin.setStatus(UserStatus.ACTIF);
        admin.setEmailVerified(true);
        userRepository.save(admin);
        audit.recordAs(admin, platform.enums.AuditAction.SUPERADMIN_CREE, "USER", admin.getId(), null, "Créé au démarrage");
        log.info("Super administrateur créé : {}", mail);
    }
}
