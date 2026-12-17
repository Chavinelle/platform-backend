package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import platform.configs.AppClock;
import platform.configs.Branding;
import platform.dto.request.ManualApplicationRequest;
import platform.dto.response.ManualApplicationResponse;
import platform.entities.*;
import platform.enums.ApplicationDocumentKind;
import platform.enums.ApplicationSource;
import platform.enums.ApplicationStatus;
import platform.enums.JobStatus;
import platform.exception.BusinessException;
import platform.exception.ConflictException;
import platform.exception.ForbiddenActionException;
import platform.repositories.*;
import platform.security.Actor;
import platform.storage.FileKind;
import platform.storage.FileStorageService;
import platform.storage.FileValidator;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * Ajout manuel d'un candidat par le recruteur (cooptation, candidature papier…).
 * <ul>
 *   <li>Adresse déjà connue : la candidature est rattachée au compte candidat existant (pas de doublon).</li>
 *   <li>Adresse inconnue : un compte « invité » est créé, sans mot de passe utilisable.
 *       Le candidat l'active avec « Mot de passe oublié », qui vérifie aussi son adresse.</li>
 * </ul>
 * Dans les deux cas le candidat est prévenu par e-mail et peut retirer sa candidature depuis son espace.
 */
@Service
@RequiredArgsConstructor
public class ManualApplicationService {

    private static final String APPLICATIONS_FOLDER = "applications";
    private static final long MAX_CV_BYTES = 5L * 1024 * 1024;
    private static final Set<FileKind> CV_KINDS = EnumSet.of(FileKind.PDF, FileKind.DOCX);
    private static final Set<JobStatus> OPEN_STATUSES = EnumSet.of(JobStatus.PUBLIEE, JobStatus.SUSPENDUE, JobStatus.CLOTUREE);
    private static final Set<ApplicationSource> MANUAL_SOURCES = EnumSet.of(
            ApplicationSource.COOPTATION, ApplicationSource.MANUEL, ApplicationSource.RESEAUX_SOCIAUX, ApplicationSource.AUTRE);
    private static final String ALREADY_APPLIED = "Ce candidat a déjà une candidature pour cette offre";

    private final RecruiterApplicationService applications;
    private final ApplicationService applicationService;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final CandidateProfileRepository profileRepository;
    private final ApplicationRepository applicationRepository;
    private final ApplicationDocumentRepository documentRepository;
    private final ApplicationHistoryRepository historyRepository;
    private final ApplicationNoteRepository noteRepository;
    private final FileStorageService storage;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final AppClock clock;
    private final SecureRandom random = new SecureRandom();

    @Value("${platform.frontend-url:http://localhost:4200}")
    private String frontendUrl;

    @Transactional
    public ManualApplicationResponse add(Actor actor, Long jobId, ManualApplicationRequest req, MultipartFile cv) {
        if (!RecruiterApplicationService.canManage(actor)) {
            throw new ForbiddenActionException("Un manager ne peut pas ajouter de candidat");
        }
        if (!req.consent()) {
            throw new BusinessException("Confirmez que le candidat a accepté le traitement de ses données");
        }
        if (!MANUAL_SOURCES.contains(req.source())) {
            throw new BusinessException("Origine invalide pour un ajout manuel");
        }
        Job job = applications.findJob(actor, jobId);
        if (!OPEN_STATUSES.contains(job.getStatus())) {
            throw new BusinessException("On ne peut ajouter un candidat qu'à une offre publiée, suspendue ou clôturée");
        }
        // tout est vérifié AVANT la moindre écriture
        FileKind cvKind = cv == null || cv.isEmpty() ? null : FileValidator.validate(cv, CV_KINDS, MAX_CV_BYTES);
        String email = req.email().trim().toLowerCase();

        Optional<User> existing = userRepository.findByEmailIgnoreCase(email);
        CandidateProfile profile;
        if (existing.isPresent()) {
            profile = profileRepository.findByUserId(existing.get().getId())
                    .orElseThrow(() -> new BusinessException(
                            "Cette adresse e-mail appartient à un compte entreprise, pas à un candidat"));
            if (applicationRepository.existsByJobIdAndCandidateId(jobId, profile.getId())) {
                throw new ConflictException(ALREADY_APPLIED);
            }
        } else {
            profile = createGuest(req, email);
        }

        PipelineStage entry = applicationService.entryStage(job);
        Application app = new Application();
        app.setJob(job);
        app.setCandidate(profile);
        app.setStage(entry);
        app.setStatus(ApplicationStatus.RECUE);
        app.setSource(req.source());
        app.setConsentAt(clock.now());               // accord recueilli par le recruteur
        app.setAppliedAt(clock.now());
        try {
            applicationRepository.saveAndFlush(app);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException(ALREADY_APPLIED);
        }

        if (cvKind != null) {
            storeCv(app, cv, cvKind);
        }

        User author = userRepository.getReferenceById(actor.userId());
        ApplicationHistory history = new ApplicationHistory();
        history.setApplication(app);
        history.setToStageName(entry.getName());
        history.setToStatus(ApplicationStatus.RECUE);
        history.setAuthor(author);
        history.setReason(origin(req));               // interne (RG7)
        historyRepository.save(history);

        String comment = clean(req.comment());
        if (comment != null) {
            ApplicationNote note = new ApplicationNote();
            note.setApplication(app);
            note.setAuthor(author);
            note.setContent(comment);
            noteRepository.save(note);
        }

        boolean existingAccount = existing.isPresent();
        sendAfterCommit(email, subject(job), existingAccount
                ? existingAccountMail(profile, job)
                : newAccountMail(profile, job, email));

        String message = existingAccount
                ? "Un compte candidat existait déjà pour cette adresse : la candidature y a été rattachée "
                  + "(le profil existant n'a pas été modifié). Le candidat a été prévenu par e-mail."
                : "Candidature ajoutée. Le candidat a reçu un e-mail pour activer son compte et suivre sa candidature.";
        return new ManualApplicationResponse(app.getId(), existingAccount, message);
    }

    // =================== Compte invité ===================

    /** Le mot de passe est aléatoire et jamais communiqué : le candidat en choisit un via « Mot de passe oublié ». */
    private CandidateProfile createGuest(ManualApplicationRequest req, String email) {
        byte[] secret = new byte[32];
        random.nextBytes(secret);

        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(Base64.getEncoder().encodeToString(secret)));
        user.setFirstName(req.firstName().trim());
        user.setLastName(req.lastName().trim());
        user.setRole(roleRepository.findByName("CANDIDAT")
                .orElseThrow(() -> new IllegalStateException("Rôle introuvable : CANDIDAT")));
        user.setEmailVerified(false);
        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Ce candidat vient d'être créé par ailleurs. Réessayez.");
        }

        CandidateProfile profile = new CandidateProfile();
        profile.setUser(user);
        profile.setFirstName(user.getFirstName());
        profile.setLastName(user.getLastName());
        profile.setPhone(clean(req.phone()));
        profile.setCity(clean(req.city()));
        profile.setCountry(clean(req.country()));
        profile.setHeadline(clean(req.headline()));
        return profileRepository.save(profile);
    }

    // =================== CV ===================

    private void storeCv(Application app, MultipartFile file, FileKind kind) {
        String storedName = storage.store(file, APPLICATIONS_FOLDER, kind);
        storage.deleteIfNotCommitted(APPLICATIONS_FOLDER, storedName);   // pas de fichier orphelin en cas d'échec

        ApplicationDocument d = new ApplicationDocument();
        d.setApplication(app);
        d.setKind(ApplicationDocumentKind.CV);
        d.setOriginalName(DocumentService.safeName(file.getOriginalFilename()));
        d.setStoredName(storedName);
        d.setContentType(kind.mimeType());           // type détecté, pas celui annoncé par le navigateur
        d.setSizeBytes(file.getSize());
        documentRepository.save(d);
    }

    // =================== E-mails ===================

    private String newAccountMail(CandidateProfile c, Job job, String email) {
        String link = frontendUrl + "/mot-de-passe-oublie?email=" + URLEncoder.encode(email, StandardCharsets.UTF_8);
        return """
                Bonjour %s,

                %s a enregistré votre candidature au poste « %s » sur %s, sa plateforme de recrutement.

                Pour suivre son avancement et compléter votre profil, créez votre mot de passe :
                %s

                Si vous n'êtes pas à l'origine de cette candidature, contactez %s ou retirez-la depuis votre espace.

                Cordialement,
                L'équipe recrutement de %s""".formatted(
                c.getFirstName(), companyName(job), job.getTitle(), Branding.NAME, link, companyName(job), companyName(job));
    }

    private String existingAccountMail(CandidateProfile c, Job job) {
        return """
                Bonjour %s,

                %s a ajouté une candidature au poste « %s » à votre espace candidat.
                Vous pouvez la suivre (ou la retirer) depuis votre espace : %s/candidat/candidatures

                Cordialement,
                L'équipe recrutement de %s""".formatted(
                c.getFirstName(), companyName(job), job.getTitle(), frontendUrl, companyName(job));
    }

    /** L'e-mail part seulement si la candidature est réellement enregistrée. */
    private void sendAfterCommit(String to, String subject, String body) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                emailService.send(to, subject, body);
            }
        });
    }

    private static String subject(Job job) {
        return "Votre candidature « " + job.getTitle() + " » – " + companyName(job);
    }

    private static String companyName(Job job) {
        return job.getCompany().getName();
    }

    // =================== Outils ===================

    private static String origin(ManualApplicationRequest req) {
        String referredBy = clean(req.referredBy());
        return switch (req.source()) {
            case COOPTATION -> "Ajout manuel – cooptation" + (referredBy == null ? "" : " (recommandé par " + referredBy + ")");
            case MANUEL -> "Ajout manuel – candidature reçue hors plateforme";
            case RESEAUX_SOCIAUX -> "Ajout manuel – réseaux sociaux";
            default -> "Ajout manuel";
        };
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
