package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.request.OnlineTestRequest;
import platform.dto.response.OnlineTestResponse;
import platform.dto.response.TestQuestionResponse;
import platform.entities.OnlineTest;
import platform.entities.TestQuestion;
import platform.exception.BusinessException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.CompanyRepository;
import platform.repositories.OnlineTestRepository;
import platform.repositories.TestAttemptRepository;
import platform.repositories.TestQuestionRepository;
import platform.repositories.UserRepository;
import platform.security.Actor;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Tests en ligne de l'entreprise (7.5) : titre, consignes, durée et questions ordonnées de la banque.
 * <ul>
 *   <li>Un test déjà envoyé à un candidat n'est plus modifiable (les résultats doivent rester justes) :
 *       on le duplique.</li>
 *   <li>Supprimer un test jamais envoyé le supprime ; sinon il est archivé.</li>
 *   <li>Une question archivée ne peut plus être ajoutée, mais reste dans les tests qui la contenaient.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class OnlineTestService {

    private final OnlineTestRepository testRepository;
    private final TestQuestionRepository questionRepository;
    private final TestAttemptRepository attemptRepository;
    private final TestQuestionService questionService;
    private final CompanyRepository companyRepository;
    private final UserRepository userRepository;

    // =================== Lecture ===================

    @Transactional(readOnly = true)
    public List<OnlineTestResponse> list(Actor actor, boolean includeArchived) {
        TestQuestionService.Usage usage = questionService.usage(actor.companyId());
        Set<Long> sent = attemptRepository.findSentTestIds(actor.companyId());
        return testRepository.findByCompanyIdOrderByTitleAsc(actor.companyId()).stream()
                .filter(t -> includeArchived || !t.isArchived())
                .map(t -> toResponse(t, usage, sent.contains(t.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public OnlineTestResponse get(Actor actor, Long id) {
        return respond(actor, find(actor, id));
    }

    // =================== Écriture ===================

    @Transactional
    public OnlineTestResponse create(Actor actor, OnlineTestRequest req) {
        TestQuestionService.ensureCanEdit(actor);
        OnlineTest t = new OnlineTest();
        t.setCompany(companyRepository.getReferenceById(actor.companyId()));
        t.setCreatedBy(userRepository.getReferenceById(actor.userId()));
        apply(actor, t, req, Set.of());
        return respond(actor, testRepository.saveAndFlush(t));
    }

    @Transactional
    public OnlineTestResponse update(Actor actor, Long id, OnlineTestRequest req) {
        TestQuestionService.ensureCanEdit(actor);
        OnlineTest t = testRepository.lockByIdAndCompanyId(id, actor.companyId())
                .orElseThrow(() -> new ResourceNotFoundException("Test introuvable"));
        if (t.isArchived()) {
            throw new BusinessException("Restaurez d'abord ce test pour le modifier");
        }
        if (attemptRepository.existsByTestId(t.getId())) {
            throw new BusinessException("Ce test a déjà été envoyé à un candidat : dupliquez-le pour le modifier");
        }
        Set<Long> alreadyIn = t.getQuestions().stream().map(TestQuestion::getId).collect(Collectors.toSet());
        apply(actor, t, req, alreadyIn);
        return respond(actor, testRepository.saveAndFlush(t));
    }

    /** Copie modifiable du test, avec les mêmes questions (sauf celles archivées depuis). */
    @Transactional
    public OnlineTestResponse duplicate(Actor actor, Long id) {
        TestQuestionService.ensureCanEdit(actor);
        OnlineTest source = find(actor, id);
        List<TestQuestion> questions = source.getQuestions().stream().filter(q -> !q.isArchived()).toList();
        if (questions.isEmpty()) {
            throw new BusinessException("Toutes les questions de ce test sont archivées : rien à dupliquer");
        }
        OnlineTest t = new OnlineTest();
        t.setCompany(source.getCompany());
        t.setCreatedBy(userRepository.getReferenceById(actor.userId()));
        t.setTitle(copyTitle(source.getTitle()));
        t.setInstructions(source.getInstructions());
        t.setDurationMinutes(source.getDurationMinutes());
        t.getQuestions().addAll(questions);
        return respond(actor, testRepository.saveAndFlush(t));
    }

    /** Test jamais envoyé : supprimé. Test envoyé : archivé (les passages et résultats restent lisibles). */
    @Transactional
    public void remove(Actor actor, Long id) {
        TestQuestionService.ensureCanEdit(actor);
        OnlineTest t = find(actor, id);
        if (attemptRepository.existsByTestId(t.getId())) {
            t.setArchived(true);
        } else {
            testRepository.delete(t);
        }
    }

    @Transactional
    public OnlineTestResponse restore(Actor actor, Long id) {
        TestQuestionService.ensureCanEdit(actor);
        OnlineTest t = find(actor, id);
        t.setArchived(false);
        return respond(actor, testRepository.saveAndFlush(t));
    }

    // =================== Outils ===================

    /**
     * Applique la demande. {@code alreadyIn} : questions déjà dans le test, qu'on peut garder même archivées.
     */
    private void apply(Actor actor, OnlineTest t, OnlineTestRequest req, Set<Long> alreadyIn) {
        List<Long> ids = req.questionIds();
        if (new HashSet<>(ids).size() != ids.size()) {
            throw new BusinessException("Une même question apparaît deux fois dans le test");
        }
        Map<Long, TestQuestion> found = questionRepository.findByIdInAndCompanyId(ids, actor.companyId()).stream()
                .collect(Collectors.toMap(TestQuestion::getId, Function.identity()));
        if (found.size() != ids.size()) {
            throw new ResourceNotFoundException("Une des questions choisies est introuvable");
        }
        for (TestQuestion q : found.values()) {
            if (q.isArchived() && !alreadyIn.contains(q.getId())) {
                throw new BusinessException("La question « " + abbreviate(q.getStatement()) + " » est archivée");
            }
        }
        t.setTitle(req.title().trim());
        t.setInstructions(req.instructions() == null || req.instructions().isBlank() ? null : req.instructions().trim());
        t.setDurationMinutes(req.durationMinutes());
        t.getQuestions().clear();
        ids.forEach(id -> t.getQuestions().add(found.get(id)));
    }

    private OnlineTestResponse respond(Actor actor, OnlineTest t) {
        return toResponse(t, questionService.usage(actor.companyId()), attemptRepository.existsByTestId(t.getId()));
    }

    private static OnlineTestResponse toResponse(OnlineTest t, TestQuestionService.Usage usage, boolean sent) {
        List<TestQuestionResponse> questions = t.getQuestions().stream()
                .map(q -> TestQuestionService.toResponse(q, usage))
                .toList();
        int total = questions.stream().mapToInt(TestQuestionResponse::points).sum();
        return new OnlineTestResponse(t.getId(), t.getTitle(), t.getInstructions(), t.getDurationMinutes(),
                t.isArchived(), sent, questions.size(), total, questions, t.getCreatedAt(), t.getUpdatedAt());
    }

    private OnlineTest find(Actor actor, Long id) {
        return testRepository.findByIdAndCompanyId(id, actor.companyId())
                .orElseThrow(() -> new ResourceNotFoundException("Test introuvable"));
    }

    private static String copyTitle(String title) {
        String suffix = " (copie)";
        return title.length() + suffix.length() > 150 ? title.substring(0, 150 - suffix.length()) + suffix : title + suffix;
    }

    private static String abbreviate(String text) {
        return text.length() > 60 ? text.substring(0, 57) + "…" : text;
    }
}
