package platform.services;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import platform.configs.AppClock;
import platform.configs.Branding;
import platform.dto.response.AdminUserItem;
import platform.entities.*;
import platform.enums.*;
import platform.exception.BusinessException;
import platform.exception.ForbiddenActionException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.AuditLogRepository;
import platform.repositories.UserRepository;
import platform.storage.FileStorageService;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Droit à l'effacement (RGPD, art. 17) d'un candidat (11.8), à sa demande ou par le super administrateur.
 * <ul>
 *   <li><b>Supprimé</b> : profil (coordonnées, parcours, compétences, photo), documents et leurs fichiers,
 *       favoris, alertes, notifications, préférences, codes, présence dans les viviers.</li>
 *   <li><b>Anonymisé</b> : compte et profil (« Candidat supprimé »), e-mail remplacé par une adresse invalide,
 *       mot de passe inutilisable, auteur dans le journal d'audit (pseudonyme fixe).</li>
 *   <li><b>Vidé, trace conservée</b> : candidatures (lettre, réponses, fichiers, étiquettes), messages, notes,
 *       comptes rendus, commentaires d'évaluation, réponses aux tests. Les statuts, dates, étapes, sources et notes
 *       chiffrées restent : les statistiques des entreprises ne changent pas.</li>
 *   <li>Candidatures en cours : retirées (équipe prévenue, sans nom) ; entretiens prévus : annulés ;
 *       tests non remis : expirés.</li>
 *   <li>Définitif : le compte ne peut plus être réactivé. Un e-mail de confirmation part à l'ancienne adresse.</li>
 * </ul>
 * Requêtes JPQL uniquement (le schéma de travail n'est pas dans le search_path de la connexion).
 */
@Service
@RequiredArgsConstructor
public class AccountErasureService {

    public static final String CONFIRMATION = "SUPPRIMER";
    static final String FIRST_NAME = "Candidat";
    static final String LAST_NAME = "supprimé";
    private static final String ERASED = "[Contenu supprimé : le candidat a exercé son droit à l'effacement]";
    private static final Set<ApplicationStatus> ACTIVE = EnumSet.of(ApplicationStatus.RECUE, ApplicationStatus.EN_COURS);

    private final EntityManager em;
    private final UserRepository userRepository;
    private final AuditLogRepository auditLogRepository;
    private final AuditService audit;
    private final NotificationService notifications;
    private final FileStorageService storage;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final AppClock clock;

    /** Adresse remplaçant l'e-mail (unique, réservée : « .invalid » ne peut recevoir aucun courrier). */
    public static String pseudonym(Long userId) {
        return "compte-efface-" + userId + "@anonyme.invalid";
    }

    // =================== Points d'entrée ===================

    /** À la demande du candidat : mot de passe et saisie de « SUPPRIMER » exigés. */
    @Transactional
    public void eraseOwnAccount(Long userId, String password, String confirmation) {
        User u = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("Compte introuvable"));
        if (!CONFIRMATION.equals(confirmation == null ? null : confirmation.strip())) {
            throw new BusinessException("Saisissez « " + CONFIRMATION + " » pour confirmer");
        }
        if (password == null || !passwordEncoder.matches(password, u.getPasswordHash())) {
            throw new BusinessException("Mot de passe incorrect");
        }
        erase(u);
        // auteur : le compte lui-même, déjà anonymisé (aucun e-mail réel dans le journal)
        audit.recordAs(u, AuditAction.COMPTE_EFFACE, "USER", u.getId(), null, "À la demande du candidat");
    }

    /** Par le super administrateur, sur demande reçue hors plateforme (motif obligatoire, sans donnée personnelle). */
    @Transactional
    public AdminUserItem eraseByAdmin(Long adminId, Long userId, String reason) {
        if (adminId.equals(userId)) {
            throw new ForbiddenActionException("Vous ne pouvez pas effacer votre propre compte");
        }
        User u = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("Compte introuvable"));
        if (!"CANDIDAT".equals(u.getRole().getName())) {
            throw new BusinessException("Seuls les comptes candidats peuvent être effacés ici : "
                    + "un membre d'entreprise est désactivé par son administrateur");
        }
        erase(u);
        audit.record(AuditAction.COMPTE_EFFACE, "USER", u.getId(), null, "Par l'administrateur : " + reason.strip());
        return new AdminUserItem(u.getId(), u.getFirstName(), u.getLastName(), u.getEmail(), u.getRole().getName(),
                u.getStatus(), u.isEmailVerified(), null, null, u.getCreatedAt(), u.getErasedAt());
    }

    // =================== Effacement ===================

    private void erase(User u) {
        if (u.getErasedAt() != null) {
            throw new BusinessException("Les données de ce compte ont déjà été effacées");
        }
        String originalEmail = u.getEmail();
        String originalFirstName = u.getFirstName();

        CandidateProfile p = em.createQuery("select p from CandidateProfile p where p.user.id = :id", CandidateProfile.class)
                .setParameter("id", u.getId()).getResultStream().findFirst().orElse(null);
        if (p != null) eraseCandidateData(u, p);

        // données liées au compte
        em.createQuery("delete from VerificationCode v where v.user.id = :id").setParameter("id", u.getId()).executeUpdate();
        em.createQuery("delete from Notification n where n.user.id = :id").setParameter("id", u.getId()).executeUpdate();
        em.createQuery("delete from NotificationPreference n where n.user.id = :id").setParameter("id", u.getId()).executeUpdate();

        // compte anonymisé, impossible à réutiliser
        String pseudonym = pseudonym(u.getId());
        u.setFirstName(FIRST_NAME);
        u.setLastName(LAST_NAME);
        u.setEmail(pseudonym);
        u.setPasswordHash(passwordEncoder.encode(UUID.randomUUID() + "-" + UUID.randomUUID()));
        u.setStatus(UserStatus.DESACTIVE);
        u.setEmailVerified(false);
        u.setFailedLoginAttempts(0);
        u.setLockedUntil(null);
        u.setTermsAcceptedAt(null);
        u.setErasedAt(clock.now());
        userRepository.saveAndFlush(u);

        auditLogRepository.pseudonymizeActor(u.getId(), pseudonym);
        confirmByEmail(originalEmail, originalFirstName);
    }

    private void eraseCandidateData(User u, CandidateProfile p) {
        List<String> names = namesOf(u, p);

        // ---- fichiers : supprimés du disque une fois la transaction validée ----
        em.createQuery("select d.storedName from Document d where d.profile.id = :id", String.class)
                .setParameter("id", p.getId()).getResultList()
                .forEach(f -> storage.deleteAfterCommit("documents", f));
        if (p.getPhotoPath() != null) storage.deleteAfterCommit("photos", p.getPhotoPath());

        // ---- profil : sections supprimées ----
        for (String entity : List.of("Document", "Experience", "Education", "Skill", "Language")) {
            em.createQuery("delete from " + entity + " x where x.profile.id = :id").setParameter("id", p.getId()).executeUpdate();
        }
        for (String entity : List.of("SavedJob", "JobAlert")) {
            em.createQuery("delete from " + entity + " x where x.candidate.id = :id").setParameter("id", p.getId()).executeUpdate();
        }
        // viviers : entités chargées pour retirer aussi les étiquettes et l'appartenance aux listes
        em.createQuery("select t from TalentPoolEntry t where t.candidate.id = :id", TalentPoolEntry.class)
                .setParameter("id", p.getId()).getResultList()
                .forEach(t -> { t.getTags().clear(); t.getLists().clear(); em.remove(t); });
        em.flush();

        // ---- candidatures : contenu vidé, trace conservée ----
        List<Application> apps = em.createQuery("select a from Application a where a.candidate.id = :id", Application.class)
                .setParameter("id", p.getId()).getResultList();
        if (!apps.isEmpty()) eraseApplications(u, apps, names);

        // ---- profil anonymisé ----
        p.setFirstName(FIRST_NAME);
        p.setLastName(LAST_NAME);
        p.setPhone(null);
        p.setCity(null);
        p.setCountry(null);
        p.setSummary(null);
        p.setPhotoPath(null);
        p.setHeadline(null);
        p.setBirthDate(null);
        p.setLinkedinUrl(null);
        p.setGithubUrl(null);
        p.setPortfolioUrl(null);
        p.setDesiredContractType(null);
        p.setDesiredLocation(null);
        p.setMobile(false);
        p.setExpectedSalary(null);
        p.setVisibility(ProfileVisibility.PRIVE);
    }

    private void eraseApplications(User u, List<Application> apps, List<String> names) {
        List<Long> ids = apps.stream().map(Application::getId).toList();

        em.createQuery("select d.storedName from ApplicationDocument d where d.application.id in :ids", String.class)
                .setParameter("ids", ids).getResultList()
                .forEach(f -> storage.deleteAfterCommit("applications", f));
        update("delete from ApplicationDocument d where d.application.id in :ids", ids);
        update("update ApplicationAnswer x set x.answerText = null where x.application.id in :ids", ids);
        update("update ApplicationMessage m set m.body = :erased where m.application.id in :ids", ids);
        update("update ApplicationNote n set n.content = :erased where n.application.id in :ids", ids);
        update("update ApplicationHistory h set h.reason = null, h.candidateMessage = null where h.application.id in :ids", ids);
        update("update InterviewReport r set r.content = :erased where r.interview.id in "
                + "(select i.id from Interview i where i.application.id in :ids)", ids);
        update("update Evaluation e set e.comment = null where e.application.id in :ids", ids);
        update("update EvaluationScore s set s.comment = null where s.evaluation.id in "
                + "(select e.id from Evaluation e where e.application.id in :ids)", ids);
        update("update TestAttemptAnswer x set x.answerText = null, x.graderComment = null where x.attempt.id in "
                + "(select t.id from TestAttempt t where t.application.id in :ids)", ids);

        // entretiens encore prévus : annulés ; les entretiens passés gardent leur statut
        em.createQuery("update Interview i set i.status = :cancelled, i.cancelReason = 'Compte du candidat supprimé' "
                        + "where i.application.id in :ids and i.status in :active")
                .setParameter("cancelled", InterviewStatus.ANNULE).setParameter("active", InterviewStatus.ACTIVE)
                .setParameter("ids", ids).executeUpdate();
        update("update Interview i set i.candidateComment = null where i.application.id in :ids", ids);
        // tests non remis : expirés (le lien personnel ne fonctionne plus)
        em.createQuery("update TestAttempt t set t.status = :expired where t.application.id in :ids and t.status in :open")
                .setParameter("expired", TestAttemptStatus.EXPIRE)
                .setParameter("open", EnumSet.of(TestAttemptStatus.ENVOYE, TestAttemptStatus.COMMENCE))
                .setParameter("ids", ids).executeUpdate();

        // le nom du candidat disparaît aussi des notifications reçues par les recruteurs
        for (Application a : apps) {
            String link = NotificationService.companyLink(a);
            for (String name : names) {
                em.createQuery("update Notification n set n.title = replace(n.title, :name, :anon), "
                                + "n.body = replace(n.body, :name, :anon) "
                                + "where n.link = :link or n.link like :anchor or n.link like :query or n.link like :sub")
                        .setParameter("name", name).setParameter("anon", FIRST_NAME + " " + LAST_NAME)
                        .setParameter("link", link).setParameter("anchor", link + "#%")
                        .setParameter("query", link + "?%").setParameter("sub", link + "/%")
                        .executeUpdate();
            }
        }
        // (aucune de ces lignes n'est chargée en mémoire : les requêtes groupées ne laissent rien de périmé)
        for (Application a : apps) {
            a.setCoverLetter(null);
            a.getTags().clear();
            if (ACTIVE.contains(a.getStatus())) withdraw(u, a);
        }
    }

    /** Candidature en cours : retirée, comme si le candidat l'avait retirée lui-même (sans son nom). */
    private void withdraw(User u, Application a) {
        ApplicationStatus from = a.getStatus();
        String fromStage = a.getStage() == null ? null : a.getStage().getName();
        em.createQuery("select s from PipelineStage s where s.job.id = :job and s.kind = :kind order by s.sortOrder",
                        PipelineStage.class)
                .setParameter("job", a.getJob().getId()).setParameter("kind", StageKind.REJET)
                .getResultStream().findFirst().ifPresent(a::setStage);
        a.setStatus(ApplicationStatus.RETIREE);
        a.setWithdrawnAt(clock.now());

        ApplicationHistory h = new ApplicationHistory();
        h.setApplication(a);
        h.setFromStageName(fromStage);
        h.setToStageName(a.getStage() == null ? null : a.getStage().getName());
        h.setFromStatus(from);
        h.setToStatus(ApplicationStatus.RETIREE);
        h.setReason("Compte du candidat supprimé (droit à l'effacement)");
        em.persist(h);

        notifications.notify(NotificationType.CANDIDATURE_RETIREE, NotificationService.recruitmentTeam(a.getJob()), u.getId(),
                "Candidature retirée : compte du candidat supprimé",
                "Poste « " + a.getJob().getTitle() + " »", NotificationService.companyLink(a), null);
    }

    // =================== Outils ===================

    private void update(String jpql, List<Long> ids) {
        var q = em.createQuery(jpql).setParameter("ids", ids);
        if (jpql.contains(":erased")) q.setParameter("erased", ERASED);     // texte en paramètre (apostrophes)
        q.executeUpdate();
    }

    /** Noms sous lesquels le candidat apparaît (profil et compte peuvent différer), du plus long au plus court. */
    private static List<String> namesOf(User u, CandidateProfile p) {
        Set<String> names = new LinkedHashSet<>();
        names.add(p.getFirstName() + " " + p.getLastName());
        if (u.getFirstName() != null && u.getLastName() != null) names.add(u.getFirstName() + " " + u.getLastName());
        List<String> sorted = new ArrayList<>(names);
        sorted.removeIf(n -> n.isBlank());
        sorted.sort((x, y) -> y.length() - x.length());
        return sorted;
    }

    private void confirmByEmail(String to, String firstName) {
        String subject = "Vos données ont été supprimées";
        String body = "Bonjour " + firstName + ",\n\n"
                + "Conformément à votre droit à l'effacement, votre compte et vos données personnelles ont été supprimés "
                + "de " + Branding.NAME + " : profil, documents, candidatures (contenu), messages et favoris.\n\n"
                + "Les entreprises auxquelles vous aviez postulé ne voient plus qu'une candidature anonyme « Candidat supprimé ». "
                + "Cette adresse ne sera plus utilisée : ce message est le dernier que vous recevrez.\n\n"
                + Branding.SIGNATURE;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                emailService.send(to, subject, body);
            }
        });
    }
}
