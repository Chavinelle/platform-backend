package platform.services;

import jakarta.persistence.criteria.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.request.TalentPoolRequests;
import platform.dto.response.PageResponse;
import platform.dto.response.TalentPoolViews.*;
import platform.entities.*;
import platform.enums.ApplicationSource;
import platform.enums.ApplicationStatus;
import platform.enums.JobStatus;
import platform.enums.NotificationType;
import platform.exception.BusinessException;
import platform.exception.ConflictException;
import platform.exception.ForbiddenActionException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.*;
import platform.security.Actor;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Vivier de talents de chaque entreprise (10.6).
 * <ul>
 *   <li>Isolation : une entreprise ne voit et ne modifie que son propre vivier.</li>
 *   <li>RGPD : le candidat est prévenu à l'ajout, voit les entreprises qui le conservent et peut se retirer ;
 *       une entrée expire après {@value #RETENTION_MONTHS} mois sans activité.</li>
 *   <li>La note est interne (RG7). Administrateur et recruteurs modifient ; un manager consulte.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TalentPoolService {

    static final int RETENTION_MONTHS = 24;
    private static final Set<JobStatus> PROPOSABLE = EnumSet.of(JobStatus.PUBLIEE, JobStatus.SUSPENDUE);

    private final TalentPoolRepository poolRepository;
    private final TalentListRepository listRepository;
    private final RecruiterApplicationService applications;
    private final ApplicationService applicationService;
    private final ApplicationRepository applicationRepository;
    private final ApplicationHistoryRepository historyRepository;
    private final CandidateProfileRepository profileRepository;
    private final SkillRepository skillRepository;
    private final UserRepository userRepository;
    private final CompanyRepository companyRepository;
    private final NotificationService notifications;
    private final EmailService emailService;
    private final AppClock clock;

    @Value("${platform.frontend-url:http://localhost:4200}")
    private String frontendUrl;

    // =================== Entreprise ===================

    @Transactional
    public Item add(Actor actor, TalentPoolRequests.Add req) {
        ensureCanManage(actor);
        Application a = applications.findApplication(actor, req.applicationId());
        CandidateProfile c = a.getCandidate();
        Optional<TalentPoolEntry> existing = poolRepository.findByCompanyIdAndCandidateId(actor.companyId(), c.getId());
        if (existing.isPresent()) {
            TalentPoolEntry e = existing.get();
            apply(e, req.note(), req.tags(), false);
            touch(e);
            return toItem(e, false);
        }
        TalentPoolEntry e = new TalentPoolEntry();
        e.setCompany(companyRepository.getReferenceById(actor.companyId()));
        e.setCandidate(c);
        e.setSourceApplication(a);
        e.setAddedBy(userRepository.getReferenceById(actor.userId()));
        e.setAddedAt(clock.now());
        apply(e, req.note(), req.tags(), true);
        touch(e);
        try {
            poolRepository.saveAndFlush(e);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Ce candidat vient d'être ajouté au vivier par un collègue");
        }
        informCandidate(a, actor);
        return toItem(e, true);
    }

    @Transactional(readOnly = true)
    public PageResponse<Item> search(Actor actor, String q, String skill, String city, String tag, Long listId,
                                     int page, int size) {
        Long companyId = actor.companyId();
        Specification<TalentPoolEntry> spec = (root, query, cb) -> {
            query.distinct(true);
            Join<TalentPoolEntry, CandidateProfile> c = root.join("candidate");
            List<Predicate> p = new ArrayList<>();
            p.add(cb.equal(root.get("company").get("id"), companyId));
            if (q != null && !q.isBlank()) {
                String like = like(q);
                p.add(cb.or(cb.like(cb.lower(c.get("firstName")), like, '\\'), cb.like(cb.lower(c.get("lastName")), like, '\\'),
                        cb.like(cb.lower(cb.coalesce(c.get("headline"), "")), like, '\\')));
            }
            if (city != null && !city.isBlank()) p.add(cb.like(cb.lower(cb.coalesce(c.get("city"), "")), like(city), '\\'));
            if (skill != null && !skill.isBlank()) {
                Subquery<Long> sq = query.subquery(Long.class);
                Root<Skill> s = sq.from(Skill.class);
                sq.select(s.get("id")).where(cb.equal(s.get("profile"), c), cb.like(cb.lower(s.get("name")), like(skill), '\\'));
                p.add(cb.exists(sq));
            }
            if (tag != null && !tag.isBlank()) {
                Join<TalentPoolEntry, String> t = root.join("tags");
                p.add(cb.equal(cb.lower(t), tag.trim().toLowerCase()));
            }
            if (listId != null) {
                Join<TalentPoolEntry, TalentList> l = root.join("lists");
                p.add(cb.equal(l.get("id"), listId));
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
        Page<TalentPoolEntry> result = poolRepository.findAll(spec, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50),
                Sort.by(Sort.Order.desc("lastActivityAt"), Sort.Order.desc("id"))));
        return new PageResponse<>(result.getContent().stream().map(e -> toItem(e, false)).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public List<String> tags(Actor actor) {
        return poolRepository.findTags(actor.companyId());
    }

    @Transactional
    public Item update(Actor actor, Long entryId, TalentPoolRequests.Update req) {
        ensureCanManage(actor);
        TalentPoolEntry e = find(actor, entryId);
        apply(e, req.note(), req.tags(), true);
        touch(e);
        return toItem(e, false);
    }

    @Transactional
    public void remove(Actor actor, Long entryId) {
        ensureCanManage(actor);
        TalentPoolEntry e = find(actor, entryId);
        e.getLists().forEach(l -> l.getMembers().remove(e));
        poolRepository.delete(e);
    }

    /** Rattache le candidat à une offre ouverte de l'entreprise (source « Vivier ») ; il en est prévenu. */
    @Transactional
    public Long propose(Actor actor, Long entryId, Long jobId) {
        ensureCanManage(actor);
        TalentPoolEntry e = find(actor, entryId);
        Job job = applications.findJob(actor, jobId);
        if (!PROPOSABLE.contains(job.getStatus())) {
            throw new BusinessException("L'offre doit être publiée (ou suspendue) pour y proposer un candidat");
        }
        CandidateProfile c = e.getCandidate();
        if (applicationRepository.existsByJobIdAndCandidateId(job.getId(), c.getId())) {
            throw new ConflictException("Ce candidat a déjà une candidature pour cette offre");
        }
        PipelineStage entry = applicationService.entryStage(job);
        Application a = new Application();
        a.setJob(job);
        a.setCandidate(c);
        a.setStage(entry);
        a.setStatus(ApplicationStatus.RECUE);
        a.setSource(ApplicationSource.VIVIER);
        a.setConsentAt(clock.now());
        a.setAppliedAt(clock.now());
        try {
            applicationRepository.saveAndFlush(a);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Ce candidat a déjà une candidature pour cette offre");
        }
        ApplicationHistory h = new ApplicationHistory();
        h.setApplication(a);
        h.setToStageName(entry.getName());
        h.setToStatus(ApplicationStatus.RECUE);
        h.setAuthor(userRepository.getReferenceById(actor.userId()));
        h.setReason("Proposée depuis le vivier de talents");                   // interne (RG7)
        historyRepository.save(h);
        touch(e);

        String company = job.getCompany().getName();
        notifications.notify(NotificationType.VIVIER, List.of(c.getUser()), actor.userId(),
                company + " vous propose le poste « " + job.getTitle() + " »",
                "Votre profil a été rattaché à cette offre. Vous pouvez retirer la candidature si elle ne vous intéresse pas.",
                NotificationService.candidateLink(a), null);
        // e-mail indispensable (le candidat doit savoir qu'une candidature existe à son nom) : toujours envoyé
        sendAfterCommit(c.getUser().getEmail(), "Une offre vous est proposée – " + job.getTitle() + " – " + company, """
                        Bonjour %s,

                        %s a rattaché votre profil à son offre « %s ».
                        Vous pouvez suivre cette candidature, ou la retirer si elle ne vous intéresse pas, depuis votre espace :
                        %s%s

                        Cordialement,
                        L'équipe recrutement de %s""".formatted(c.getFirstName(), company, job.getTitle(), frontendUrl,
                        NotificationService.candidateLink(a), company));
        return a.getId();
    }

    // ---- listes ----

    @Transactional(readOnly = true)
    public List<TalentListView> lists(Actor actor) {
        return listRepository.findByCompanyIdOrderByNameAsc(actor.companyId()).stream()
                .map(l -> new TalentListView(l.getId(), l.getName(), l.getMembers().size())).toList();
    }

    @Transactional
    public List<TalentListView> createList(Actor actor, String name) {
        ensureCanManage(actor);
        String clean = cleanName(name);
        if (listRepository.findByCompanyIdOrderByNameAsc(actor.companyId()).stream().anyMatch(x -> x.getName().equalsIgnoreCase(clean))) {
            throw new ConflictException("Une liste porte déjà ce nom");          // la contrainte unique couvre les créations simultanées
        }
        TalentList l = new TalentList();
        l.setCompany(companyRepository.getReferenceById(actor.companyId()));
        l.setName(clean);
        l.setCreatedBy(userRepository.getReferenceById(actor.userId()));
        try {
            listRepository.saveAndFlush(l);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Une liste porte déjà ce nom");
        }
        return lists(actor);
    }

    @Transactional
    public List<TalentListView> deleteList(Actor actor, Long listId) {
        ensureCanManage(actor);
        listRepository.delete(findList(actor, listId));
        listRepository.flush();
        return lists(actor);
    }

    @Transactional
    public Item setMembership(Actor actor, Long listId, Long entryId, boolean member) {
        ensureCanManage(actor);
        TalentList l = findList(actor, listId);
        TalentPoolEntry e = find(actor, entryId);
        if (member) {
            l.getMembers().add(e);
            e.getLists().add(l);
        } else {
            l.getMembers().remove(e);
            e.getLists().remove(l);
        }
        touch(e);
        listRepository.flush();
        return toItem(e, false);
    }

    // =================== Candidat ===================

    @Transactional(readOnly = true)
    public List<CandidatePool> myPools(Long userId) {
        return poolRepository.findByCandidateIdOrderByAddedAtDesc(profile(userId).getId()).stream()
                .map(e -> new CandidatePool(e.getId(), e.getCompany().getName(), e.getAddedAt(), e.getExpiresAt()))
                .toList();
    }

    /** Droit du candidat : se retirer du vivier d'une entreprise. */
    @Transactional
    public void leave(Long userId, Long entryId) {
        TalentPoolEntry e = poolRepository.findById(entryId)
                .filter(x -> x.getCandidate().getId().equals(profile(userId).getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Vivier introuvable"));
        e.getLists().forEach(l -> l.getMembers().remove(e));
        poolRepository.delete(e);
    }

    // =================== Conservation ===================

    /** Supprime les entrées sans activité depuis 24 mois (tâche quotidienne). */
    @Transactional
    public int purgeExpired() {
        List<Long> ids = poolRepository.findExpiredIds(clock.now());
        for (Long id : ids) {
            poolRepository.findById(id).ifPresent(e -> {
                e.getLists().forEach(l -> l.getMembers().remove(e));
                poolRepository.delete(e);
            });
        }
        if (!ids.isEmpty()) log.info("Vivier de talents : {} entrée(s) expirée(s) supprimée(s)", ids.size());
        return ids.size();
    }

    // =================== Outils ===================

    private void informCandidate(Application a, Actor actor) {
        CandidateProfile c = a.getCandidate();
        String company = a.getJob().getCompany().getName();
        notifications.notify(NotificationType.VIVIER, List.of(c.getUser()), actor.userId(),
                company + " a ajouté votre profil à son vivier de talents",
                "L'entreprise pourra vous proposer d'autres postes. Vous pouvez vous en retirer depuis votre tableau de bord.",
                "/candidat/tableau-de-bord", null);
        // information RGPD : toujours envoyée, quelles que soient les préférences
        sendAfterCommit(c.getUser().getEmail(), "Votre profil dans le vivier de talents de " + company, """
                        Bonjour %s,

                        %s a ajouté votre profil à son vivier de talents : l'entreprise pourra vous proposer d'autres postes
                        correspondant à votre profil. Votre profil y est conservé %d mois au plus sans nouvelle activité.

                        Vous pouvez vous en retirer à tout moment depuis votre tableau de bord :
                        %s/candidat/tableau-de-bord

                        Cordialement,
                        L'équipe recrutement de %s""".formatted(c.getFirstName(), company, RETENTION_MONTHS, frontendUrl, company));
    }

    private void sendAfterCommit(String to, String subject, String body) {
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        emailService.send(to, subject, body);
                    }
                });
    }

    private void touch(TalentPoolEntry e) {
        LocalDateTime now = clock.now();
        e.setLastActivityAt(now);
        e.setExpiresAt(now.plusMonths(RETENTION_MONTHS));
    }

    /** {@code replaceAll} : la note et les étiquettes remplacent les anciennes (sinon, seules les valeurs fournies). */
    private static void apply(TalentPoolEntry e, String note, List<String> tags, boolean replaceAll) {
        String n = note == null || note.isBlank() ? null : note.trim();
        if (replaceAll || n != null) e.setNote(n);
        if (tags != null) {
            LinkedHashMap<String, String> unique = new LinkedHashMap<>();          // sans doublon de casse
            for (String t : tags) unique.putIfAbsent(t.trim().toLowerCase(), t.trim().replaceAll("\\s+", " "));
            if (replaceAll) e.getTags().clear();
            Set<String> existing = new HashSet<>();
            e.getTags().forEach(t -> existing.add(t.toLowerCase()));
            unique.forEach((k, v) -> { if (!existing.contains(k)) e.getTags().add(v); });
            if (e.getTags().size() > 10) throw new BusinessException("10 étiquettes maximum");
        }
    }

    private Item toItem(TalentPoolEntry e, boolean created) {
        CandidateProfile c = e.getCandidate();
        List<String> skills = skillRepository.findByProfileIdInOrderByNameAsc(List.of(c.getId())).stream()
                .map(Skill::getName).limit(8).toList();
        User by = e.getAddedBy();
        return new Item(e.getId(), c.getId(), c.getFirstName() + " " + c.getLastName(), c.getHeadline(), c.getCity(),
                skills, new ArrayList<>(e.getTags()), e.getNote(), e.getAddedAt(), e.getExpiresAt(),
                by == null ? null : by.getFirstName() + " " + by.getLastName(),
                e.getLists().stream().sorted(Comparator.comparing(TalentList::getName))
                        .map(l -> new ListRef(l.getId(), l.getName())).toList(),
                created);
    }

    private TalentPoolEntry find(Actor actor, Long id) {
        return poolRepository.findByIdAndCompanyId(id, actor.companyId())
                .orElseThrow(() -> new ResourceNotFoundException("Candidat introuvable dans le vivier"));
    }

    private TalentList findList(Actor actor, Long id) {
        return listRepository.findByIdAndCompanyId(id, actor.companyId())
                .orElseThrow(() -> new ResourceNotFoundException("Liste introuvable"));
    }

    private CandidateProfile profile(Long userId) {
        return profileRepository.findByUserId(userId).orElseThrow(() -> new ResourceNotFoundException("Profil candidat introuvable"));
    }

    private static void ensureCanManage(Actor actor) {
        if (actor.isManager()) throw new ForbiddenActionException("Un manager consulte le vivier mais ne le modifie pas");
    }

    private static String cleanName(String raw) {
        String n = raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
        if (n.isEmpty()) throw new BusinessException("Le nom de la liste est obligatoire");
        return n;
    }

    private static String like(String v) {
        return "%" + v.trim().toLowerCase().replace("%", "\\%").replace("_", "\\_") + "%";
    }
}
