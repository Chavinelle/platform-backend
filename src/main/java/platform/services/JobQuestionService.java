package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.request.QuestionOptionRequest;
import platform.dto.request.QuestionRequest;
import platform.dto.response.QuestionOptionResponse;
import platform.dto.response.QuestionResponse;
import platform.entities.Job;
import platform.entities.JobQuestion;
import platform.entities.JobQuestionOption;
import platform.enums.JobStatus;
import platform.enums.QuestionType;
import platform.exception.BusinessException;
import platform.exception.ForbiddenActionException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.JobQuestionRepository;
import platform.repositories.JobRepository;
import platform.security.Actor;

import java.util.*;

@Service
@RequiredArgsConstructor
public class JobQuestionService {

    private static final int MAX_QUESTIONS = 10;
    private static final int MIN_OPTIONS = 2;
    private static final int MAX_OPTIONS = 10;

    private final JobRepository jobRepository;
    private final JobQuestionRepository questionRepository;

    @Transactional(readOnly = true)
    public List<QuestionResponse> list(Actor actor, Long jobId) {
        Job job = findOwned(actor, jobId);
        return questionRepository.findByJobIdOrderBySortOrderAsc(job.getId()).stream()
                .map(JobQuestionService::toResponse).toList();
    }

    @Transactional
    public List<QuestionResponse> replace(Actor actor, Long jobId, List<QuestionRequest> requests) {
        Job job = findOwned(actor, jobId);
        ensureEditable(actor, job);

        if (requests.size() > MAX_QUESTIONS) {
            throw new BusinessException("10 questions maximum par offre");
        }
        for (int i = 0; i < requests.size(); i++) {
            validate(requests.get(i), i + 1);
        }

        List<JobQuestion> existing = questionRepository.findByJobIdOrderBySortOrderAsc(jobId);
        Map<Long, JobQuestion> existingById = new HashMap<>();
        existing.forEach(q -> existingById.put(q.getId(), q));

        Set<Long> kept = new HashSet<>();
        List<JobQuestion> result = new ArrayList<>();

        for (int i = 0; i < requests.size(); i++) {
            QuestionRequest r = requests.get(i);
            JobQuestion q;
            if (r.id() != null) {
                q = existingById.get(r.id());
                if (q == null) {
                    throw new BusinessException("Question " + (i + 1) + " : question inconnue pour cette offre");
                }
                if (!kept.add(r.id())) {
                    throw new BusinessException("La même question apparaît deux fois dans la liste");
                }
            } else {
                q = new JobQuestion();
                q.setJob(job);
            }
            apply(q, r, i);
            if (q.getId() == null) {
                questionRepository.save(q);
            }
            result.add(q);
        }

        // les questions absentes de la liste envoyée sont supprimées
        existing.stream().filter(q -> !kept.contains(q.getId())).forEach(questionRepository::delete);

        questionRepository.flush();      // les identifiants des nouvelles options sont attribués
        return result.stream().map(JobQuestionService::toResponse).toList();
    }

    // =================== Règles ===================

    private void validate(QuestionRequest r, int number) {
        String where = "Question " + number + " : ";
        List<QuestionOptionRequest> options = r.options() == null ? List.of() : r.options();

        switch (r.type()) {
            case TEXTE -> {
                if (!options.isEmpty()) fail(where + "une question à réponse libre n'a pas d'options");
                if (r.knockout()) fail(where + "une question à réponse libre ne peut pas être éliminatoire");
            }
            case OUI_NON -> {
                if (!options.isEmpty()) fail(where + "une question oui/non n'a pas d'options");
                if (r.knockout() && !"OUI".equals(r.expectedAnswer()) && !"NON".equals(r.expectedAnswer())) {
                    fail(where + "indiquez la réponse attendue (OUI ou NON) pour une question éliminatoire");
                }
            }
            case CHOIX_UNIQUE, CHOIX_MULTIPLE -> {
                if (options.size() < MIN_OPTIONS || options.size() > MAX_OPTIONS) {
                    fail(where + "indiquez entre " + MIN_OPTIONS + " et " + MAX_OPTIONS + " options");
                }
                Set<String> labels = new HashSet<>();
                for (QuestionOptionRequest o : options) {
                    if (!labels.add(o.label().trim().toLowerCase())) {
                        fail(where + "deux options ont le même libellé");
                    }
                }
                if (r.knockout()) {
                    if (r.type() == QuestionType.CHOIX_MULTIPLE) {
                        fail(where + "une question à choix multiples ne peut pas être éliminatoire");
                    }
                    long accepted = options.stream().filter(QuestionOptionRequest::accepted).count();
                    if (accepted == 0 || accepted == options.size()) {
                        fail(where + "une question éliminatoire doit avoir au moins une réponse acceptée "
                                + "et au moins une réponse refusée");
                    }
                }
            }
        }
    }

    private void ensureEditable(Actor actor, Job job) {
        JobStatus status = job.getStatus();
        if (status != JobStatus.BROUILLON && status != JobStatus.EN_ATTENTE_VALIDATION) {
            throw new BusinessException(
                    "Les questions ne peuvent plus être modifiées une fois l'offre publiée");
        }
        if (!RecruiterApplicationService.visibleTo(actor, job)) {
            throw new ForbiddenActionException(RecruiterApplicationService.NOT_ON_TEAM);
        }
        if (actor.isManager()
                && !(status == JobStatus.BROUILLON && job.getCreatedBy().getId().equals(actor.userId()))) {
            throw new ForbiddenActionException("Un manager ne peut modifier que ses propres brouillons");
        }
    }

    private static void fail(String message) {
        throw new BusinessException(message);
    }

    // =================== Copie vers l'entité ===================

    private void apply(JobQuestion q, QuestionRequest r, int index) {
        q.setSortOrder(index);
        q.setLabel(r.label().trim());
        q.setQuestionType(r.type());
        q.setKnockout(r.knockout());
        q.setRequired(r.required() || r.knockout());      // une question éliminatoire est obligatoire
        q.setExpectedAnswer(r.type() == QuestionType.OUI_NON && r.knockout() ? r.expectedAnswer() : null);

        q.getOptions().clear();
        if (r.type() == QuestionType.CHOIX_UNIQUE || r.type() == QuestionType.CHOIX_MULTIPLE) {
            List<QuestionOptionRequest> options = r.options();
            for (int i = 0; i < options.size(); i++) {
                JobQuestionOption o = new JobQuestionOption();
                o.setQuestion(q);
                o.setSortOrder(i);
                o.setLabel(options.get(i).label().trim());
                o.setAccepted(!r.knockout() || options.get(i).accepted());   // sans élimination : tout est accepté
                q.getOptions().add(o);
            }
        }
    }

    private Job findOwned(Actor actor, Long jobId) {
        return jobRepository.findByIdAndCompanyId(jobId, actor.companyId())
                .orElseThrow(() -> new ResourceNotFoundException("Offre introuvable"));
    }

    private static QuestionResponse toResponse(JobQuestion q) {
        List<QuestionOptionResponse> options = q.getOptions().stream()
                .map(o -> new QuestionOptionResponse(o.getId(), o.getLabel(), o.isAccepted())).toList();
        return new QuestionResponse(q.getId(), q.getLabel(), q.getQuestionType(), q.isRequired(),
                q.isKnockout(), q.getExpectedAnswer(), options);
    }
}