package platform.services;

import platform.enums.NotificationType;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.response.*;
import platform.entities.*;
import platform.enums.ApplicationStatus;
import platform.enums.StageKind;
import platform.exception.BusinessException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.*;
import platform.storage.FileDownload;
import platform.storage.FileStorageService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MyApplicationService {

    private static final String APPLICATIONS_FOLDER = "applications";

    private final CandidateProfileRepository profileRepository;
    private final NotificationService notifications;
    private final ApplicationRepository applicationRepository;
    private final ApplicationAnswerRepository answerRepository;
    private final ApplicationDocumentRepository documentRepository;
    private final ApplicationHistoryRepository historyRepository;
    private final FileStorageService storage;
    private final ApplicationAnswerReader answerReader;
    private final AppClock clock;
    private final PipelineStageRepository stageRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public PageResponse<MyApplicationItem> list(Long userId, ApplicationStatus status, int page, int size) {
        CandidateProfile profile = profile(userId);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50),
                Sort.by(Sort.Direction.DESC, "appliedAt"));

        Page<Application> result = status == null
                ? applicationRepository.findByCandidateId(profile.getId(), pageable)
                : applicationRepository.findByCandidateIdAndStatus(profile.getId(), status, pageable);

        LocalDateTime now = clock.now();
        LocalDate today = clock.today();
        return new PageResponse<>(
                result.getContent().stream().map(a -> toItem(a, now, today)).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public MyApplicationDetail get(Long userId, Long id) {
        Application a = findOwned(userId, id);
        Job job = a.getJob();
        Company company = job.getCompany();

        List<ApplicationAnswerView> answers = answerRepository.findByApplicationIdOrderBySortOrderAsc(id).stream()
                .map(x -> new ApplicationAnswerView(x.getQuestionLabel(), answerReader.values(x))).toList();

        List<ApplicationDocumentView> documents = documentRepository.findByApplicationId(id).stream()
                .map(d -> new ApplicationDocumentView(d.getId(), d.getKind(), d.getOriginalName(), d.getSizeBytes())).toList();

        List<HistoryEntryView> history = historyRepository.findByApplicationIdOrderByCreatedAtAsc(id).stream()
                .map(h -> new HistoryEntryView(h.getCreatedAt(), label(h), h.getToStageName(), h.getToStatus(),
                        h.getCandidateMessage())).toList();          // le message, jamais le motif interne

        return new MyApplicationDetail(
                a.getId(), job.getId(), job.getTitle(),
                company.getId(), company.getName(), company.getLogoPath() != null,
                job.getCity(), job.getCountry(),
                PublicJobVisibility.isVisible(job, clock.now(), clock.today()),
                a.getStatus(), stageName(a), a.getAppliedAt(), a.getUpdatedAt(), canWithdraw(a),
                a.getCoverLetter(), answers, documents, history);
    }

    @Transactional(readOnly = true)
    public FileDownload downloadDocument(Long userId, Long applicationId, Long documentId) {
        Application a = findOwned(userId, applicationId);
        ApplicationDocument d = documentRepository.findByIdAndApplicationId(documentId, a.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Document introuvable"));
        return new FileDownload(storage.load(APPLICATIONS_FOLDER, d.getStoredName()), d.getOriginalName(), d.getContentType());
    }

    // =================== Outils ===================

    Application findOwned(Long userId, Long id) {
        return applicationRepository.findByIdAndCandidateId(id, profile(userId).getId())
                .orElseThrow(() -> new ResourceNotFoundException("Candidature introuvable"));
    }

    private CandidateProfile profile(Long userId) {
        return profileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profil candidat introuvable"));
    }

    private static MyApplicationItem toItem(Application a, LocalDateTime now, LocalDate today) {
        Job job = a.getJob();
        Company company = job.getCompany();
        return new MyApplicationItem(
                a.getId(), job.getId(), job.getTitle(),
                company.getId(), company.getName(), company.getLogoPath() != null,
                job.getCity(), job.getCountry(),
                a.getStatus(), stageName(a), a.getAppliedAt(), a.getUpdatedAt(),
                PublicJobVisibility.isVisible(job, now, today), canWithdraw(a));
    }

    private static String stageName(Application a) {
        return a.getStage() == null ? null : a.getStage().getName();
    }

    /** Une candidature peut être retirée tant qu'elle est en cours de traitement. */
    private static boolean canWithdraw(Application a) {
        return a.getStatus() == ApplicationStatus.RECUE || a.getStatus() == ApplicationStatus.EN_COURS;
    }

    /** Le texte de l'historique est composé ici : aucun motif interne ne peut s'y glisser. */
    static String label(ApplicationHistory h) {
        if (h.getFromStatus() == null && h.getFromStageName() == null) return "Candidature déposée";
        if (h.getToStatus() == ApplicationStatus.REJETEE) return "Candidature non retenue";
        if (h.getToStatus() == ApplicationStatus.EMBAUCHEE) return "Vous avez été retenu(e)";
        if (h.getToStatus() == ApplicationStatus.RETIREE) return "Candidature retirée";
        return h.getToStageName() != null
                ? "Passage à l'étape « " + h.getToStageName() + " »"
                : "Mise à jour de votre candidature";
    }

    @Transactional
    public MyApplicationDetail withdraw(Long userId, Long id) {
        Application a = findOwned(userId, id);
        if (!canWithdraw(a)) {
            throw new BusinessException("Cette candidature ne peut plus être retirée");
        }

        String fromStage = stageName(a);
        ApplicationStatus fromStatus = a.getStatus();

        // « Rejeté / Désisté » : l'étape finale prévue pour les candidatures non retenues ou retirées
        stageRepository.findByJobIdOrderBySortOrderAsc(a.getJob().getId()).stream()
                .filter(s -> s.getKind() == StageKind.REJET)
                .findFirst()
                .ifPresent(a::setStage);

        a.setStatus(ApplicationStatus.RETIREE);
        a.setWithdrawnAt(clock.now());

        ApplicationHistory history = new ApplicationHistory();
        history.setApplication(a);
        history.setFromStageName(fromStage);
        history.setToStageName(stageName(a));
        history.setFromStatus(fromStatus);
        history.setToStatus(ApplicationStatus.RETIREE);
        history.setAuthor(userRepository.getReferenceById(userId));
        history.setReason("Candidature retirée par le candidat");
        historyRepository.save(history);

        notifications.notify(NotificationType.CANDIDATURE_RETIREE, NotificationService.recruitmentTeam(a.getJob()), userId,
                "Candidature retirée : " + NotificationService.candidateName(a),
                "Poste « " + a.getJob().getTitle() + " »", NotificationService.companyLink(a), null);

        return get(userId, id);
    }
}