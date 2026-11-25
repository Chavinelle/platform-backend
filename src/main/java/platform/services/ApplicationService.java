package platform.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.request.AnswerRequest;
import platform.dto.request.ApplyRequest;
import platform.dto.response.*;
import platform.entities.*;
import platform.enums.*;
import platform.exception.BusinessException;
import platform.exception.ConflictException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.*;
import platform.storage.FileStorageService;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ApplicationService {

    private static final String ALREADY_APPLIED = "Vous avez déjà postulé à cette offre";
    private static final String DOCUMENTS_FOLDER = "documents";
    private static final String APPLICATIONS_FOLDER = "applications";
    private static final int MAX_PER_DAY = 20;
    private static final int MAX_TEXT_ANSWER = 2000;

    private final PublicJobService publicJobService;
    private final NotificationService notifications;
    private final EmailTemplateService emailTemplates;

    @org.springframework.beans.factory.annotation.Value("${platform.frontend-url:http://localhost:4200}")
    private String frontendUrl;
    private final CandidateProfileRepository profileRepository;
    private final DocumentRepository documentRepository;
    private final JobQuestionRepository questionRepository;
    private final PipelineStageRepository stageRepository;
    private final PipelineService pipelineService;
    private final ApplicationRepository applicationRepository;
    private final ApplicationAnswerRepository answerRepository;
    private final ApplicationDocumentRepository applicationDocumentRepository;
    private final ApplicationHistoryRepository historyRepository;
    private final UserRepository userRepository;
    private final FileStorageService storage;
    private final ObjectMapper objectMapper;
    private final AppClock clock;

    // =================== Formulaire ===================

    @Transactional(readOnly = true)
    public ApplicationFormResponse getForm(Long userId, Long jobId) {
        Job job = publicJobService.findVisible(jobId);
        CandidateProfile profile = profile(userId);

        Optional<Application> existing = applicationRepository.findByJobIdAndCandidateId(jobId, profile.getId());

        List<ApplicationQuestionResponse> questions = questionRepository.findByJobIdOrderBySortOrderAsc(jobId).stream()
                .map(q -> new ApplicationQuestionResponse(q.getId(), q.getLabel(), q.getQuestionType(), q.isRequired(),
                        q.getOptions().stream().map(o -> new ApplicationOptionResponse(o.getId(), o.getLabel())).toList()))
                .toList();

        List<DocumentResponse> documents = documentRepository.findByProfileIdOrderByUploadedAtDesc(profile.getId()).stream()
                .filter(d -> d.getDocType() == DocumentType.CV || d.getDocType() == DocumentType.LETTRE_MOTIVATION)
                .map(d -> new DocumentResponse(d.getId(), d.getDocType(), d.getOriginalName(), d.getContentType(),
                        d.getSizeBytes(), d.isDefaultDocument(), d.getUploadedAt()))
                .toList();

        return new ApplicationFormResponse(job.getId(), job.getTitle(), job.getCompany().getName(), job.getDeadline(),
                existing.isPresent(), existing.map(Application::getId).orElse(null), questions, documents);
    }

    // =================== Dépôt ===================

    @Transactional
    public ApplicationSummaryResponse apply(Long userId, Long jobId, ApplyRequest req) {
        if (!req.consent()) {
            throw new BusinessException("Vous devez accepter le traitement de vos données pour postuler");
        }

        Job job = publicJobService.findVisible(jobId);                   // 404 si l'offre n'est pas visible
        CandidateProfile profile = profile(userId);

        if (applicationRepository.existsByJobIdAndCandidateId(jobId, profile.getId())) {
            throw new ConflictException(ALREADY_APPLIED);
        }
        if (applicationRepository.countByCandidateIdAndAppliedAtAfter(profile.getId(), clock.now().minusDays(1)) >= MAX_PER_DAY) {
            throw new BusinessException("Limite quotidienne de candidatures atteinte (" + MAX_PER_DAY + " par 24 heures)");
        }

        // tout est vérifié AVANT la moindre écriture
        Document cv = resolveCv(profile, req.cvDocumentId());
        Document letter = resolveLetter(profile, req.coverLetterDocumentId());
        List<ApplicationAnswer> answers = evaluateAnswers(
                questionRepository.findByJobIdOrderBySortOrderAsc(jobId), req.answers());
        PipelineStage entry = entryStage(job);

        Application app = new Application();
        app.setJob(job);
        app.setCandidate(profile);
        app.setStage(entry);
        app.setStatus(ApplicationStatus.RECUE);
        app.setSource(ApplicationSource.PLATEFORME);
        app.setCoverLetter(clean(req.coverLetter()));
        app.setKnockoutFlagged(answers.stream().anyMatch(ApplicationAnswer::isKnockoutFailed));
        app.setConsentAt(clock.now());
        app.setAppliedAt(clock.now());

        try {
            applicationRepository.saveAndFlush(app);                     // la contrainte de la base tranche les doubles clics
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException(ALREADY_APPLIED);
        }

        answers.forEach(a -> a.setApplication(app));
        answerRepository.saveAll(answers);

        copyDocument(app, cv, ApplicationDocumentKind.CV);
        if (letter != null) {
            copyDocument(app, letter, ApplicationDocumentKind.LETTRE);
        }

        ApplicationHistory history = new ApplicationHistory();
        history.setApplication(app);
        history.setToStageName(entry.getName());
        history.setToStatus(ApplicationStatus.RECUE);
        history.setAuthor(userRepository.getReferenceById(userId));
        history.setReason("Candidature déposée");
        historyRepository.save(history);

        notifications.notify(NotificationType.CANDIDATURE_RECUE, NotificationService.recruitmentTeam(job), userId,
                "Nouvelle candidature : " + NotificationService.candidateName(app),
                "Poste « " + job.getTitle() + " »", NotificationService.companyLink(app), null);
        emailTemplates.sendAfterCommit(EmailTemplateType.CANDIDATURE_RECUE, app,
                Map.of("lien", frontendUrl + NotificationService.candidateLink(app)));

        return new ApplicationSummaryResponse(app.getId(), job.getId(), job.getTitle(),
                job.getCompany().getName(), app.getStatus(), entry.getName(), app.getAppliedAt());
    }

    // =================== Documents ===================

    private Document resolveCv(CandidateProfile profile, Long cvDocumentId) {
        Document cv;
        if (cvDocumentId != null) {
            cv = documentRepository.findByIdAndProfileId(cvDocumentId, profile.getId())
                    .orElseThrow(() -> new BusinessException("CV introuvable"));
            if (cv.getDocType() != DocumentType.CV) {
                throw new BusinessException("Le document choisi comme CV n'est pas un CV");
            }
        } else {
            cv = documentRepository.findFirstByProfileIdAndDocTypeAndDefaultDocumentTrue(profile.getId(), DocumentType.CV)
                    .orElseThrow(() -> new BusinessException(
                            "Ajoutez un CV à votre profil (ou choisissez-en un) pour postuler"));
        }
        return cv;
    }

    private Document resolveLetter(CandidateProfile profile, Long letterDocumentId) {
        if (letterDocumentId == null) return null;
        Document letter = documentRepository.findByIdAndProfileId(letterDocumentId, profile.getId())
                .orElseThrow(() -> new BusinessException("Lettre de motivation introuvable"));
        if (letter.getDocType() != DocumentType.LETTRE_MOTIVATION) {
            throw new BusinessException("Le document choisi comme lettre n'est pas une lettre de motivation");
        }
        return letter;
    }

    /** Copie le fichier dans la candidature : elle ne dépend plus des changements ultérieurs du profil. */
    private void copyDocument(Application app, Document source, ApplicationDocumentKind kind) {
        String newName;
        try {
            newName = storage.copy(DOCUMENTS_FOLDER, source.getStoredName(), APPLICATIONS_FOLDER);
        } catch (ResourceNotFoundException e) {
            throw new BusinessException("Le fichier « " + source.getOriginalName()
                    + " » est introuvable. Envoyez-le à nouveau depuis votre profil.");
        }
        storage.deleteIfNotCommitted(APPLICATIONS_FOLDER, newName);

        ApplicationDocument d = new ApplicationDocument();
        d.setApplication(app);
        d.setKind(kind);
        d.setOriginalName(source.getOriginalName());
        d.setStoredName(newName);
        d.setContentType(source.getContentType());
        d.setSizeBytes(source.getSizeBytes());
        applicationDocumentRepository.save(d);
    }

    // =================== Réponses ===================

    private List<ApplicationAnswer> evaluateAnswers(List<JobQuestion> questions, List<AnswerRequest> requested) {
        Set<Long> questionIds = questions.stream().map(JobQuestion::getId).collect(Collectors.toSet());
        Map<Long, AnswerRequest> byQuestion = new HashMap<>();
        if (requested != null) {
            for (AnswerRequest a : requested) {
                if (!questionIds.contains(a.questionId())) {
                    throw new BusinessException("Une réponse concerne une question qui ne fait pas partie de cette offre");
                }
                if (byQuestion.put(a.questionId(), a) != null) {
                    throw new BusinessException("Une même question a reçu plusieurs réponses");
                }
            }
        }

        List<ApplicationAnswer> result = new ArrayList<>();
        for (int i = 0; i < questions.size(); i++) {
            JobQuestion q = questions.get(i);
            answer(q, byQuestion.get(q.getId()), i + 1).ifPresent(result::add);
        }
        return result;
    }

    private Optional<ApplicationAnswer> answer(JobQuestion q, AnswerRequest a, int number) {
        String where = "Question " + number + " : ";
        QuestionType type = q.getQuestionType();

        ApplicationAnswer row = new ApplicationAnswer();
        row.setQuestion(q);
        row.setQuestionLabel(q.getLabel());
        row.setQuestionType(type);
        row.setSortOrder(number - 1);

        // ---- réponse libre et oui/non ----
        if (type == QuestionType.TEXTE || type == QuestionType.OUI_NON) {
            String text = a == null || a.text() == null ? "" : a.text().trim();
            if (text.isEmpty()) {
                if (q.isRequired()) throw new BusinessException(where + "réponse obligatoire");
                return Optional.empty();
            }
            if (type == QuestionType.TEXTE) {
                if (text.length() > MAX_TEXT_ANSWER) {
                    throw new BusinessException(where + "réponse trop longue (" + MAX_TEXT_ANSWER + " caractères maximum)");
                }
                row.setAnswerText(text);
            } else {
                String yesNo = text.toUpperCase();
                if (!yesNo.equals("OUI") && !yesNo.equals("NON")) {
                    throw new BusinessException(where + "répondez par OUI ou par NON");
                }
                row.setAnswerText(yesNo);
                row.setKnockoutFailed(q.isKnockout() && !yesNo.equals(q.getExpectedAnswer()));
            }
            return Optional.of(row);
        }

        // ---- choix unique et choix multiple ----
        List<Long> ids = a == null || a.optionIds() == null ? List.of() : a.optionIds().stream().distinct().toList();
        if (ids.isEmpty()) {
            if (q.isRequired()) throw new BusinessException(where + "réponse obligatoire");
            return Optional.empty();
        }
        Map<Long, JobQuestionOption> options = q.getOptions().stream()
                .collect(Collectors.toMap(JobQuestionOption::getId, o -> o));
        List<JobQuestionOption> selected = new ArrayList<>();
        for (Long id : ids) {
            JobQuestionOption option = options.get(id);
            if (option == null) throw new BusinessException(where + "option inconnue");
            selected.add(option);
        }

        if (type == QuestionType.CHOIX_UNIQUE) {
            if (selected.size() != 1) throw new BusinessException(where + "choisissez une seule réponse");
            row.setAnswerText(selected.get(0).getLabel());
            row.setKnockoutFailed(q.isKnockout() && !selected.get(0).isAccepted());
        } else {
            try {
                row.setAnswerText(objectMapper.writeValueAsString(selected.stream().map(JobQuestionOption::getLabel).toList()));
            } catch (JsonProcessingException e) {
                throw new IllegalStateException(e);
            }
        }
        return Optional.of(row);
    }

    // =================== Outils ===================

    PipelineStage entryStage(Job job) {
        List<PipelineStage> stages = stageRepository.findByJobIdOrderBySortOrderAsc(job.getId());
        if (stages.isEmpty()) {
            pipelineService.createForJob(job);                            // offre créée avant la phase 3.6
            stages = stageRepository.findByJobIdOrderBySortOrderAsc(job.getId());
        }
        return stages.stream().filter(s -> s.getKind() == StageKind.ENTREE).findFirst()
                .orElseThrow(() -> new IllegalStateException("Pipeline sans étape d'entrée pour l'offre " + job.getId()));
    }

    private CandidateProfile profile(Long userId) {
        return profileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profil candidat introuvable"));
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}