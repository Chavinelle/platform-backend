package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.request.TestOptionRequest;
import platform.dto.request.TestQuestionRequest;
import platform.dto.response.TestOptionResponse;
import platform.dto.response.TestQuestionResponse;
import platform.entities.TestQuestion;
import platform.entities.TestQuestionOption;
import platform.enums.TestQuestionType;
import platform.exception.BusinessException;
import platform.exception.ForbiddenActionException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.CompanyRepository;
import platform.repositories.OnlineTestRepository;
import platform.repositories.TestAttemptRepository;
import platform.repositories.TestQuestionRepository;
import platform.repositories.UserRepository;
import platform.security.Actor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Banque de questions de l'entreprise (7.5).
 * <ul>
 *   <li>QCM à réponse unique (exactement une bonne réponse), QCM à réponses multiples (au moins une),
 *       question ouverte, exercice de code (ces deux derniers sont corrigés à la main).</li>
 *   <li>Une question qui fait partie d'un test déjà envoyé à un candidat n'est plus modifiable :
 *       on la duplique pour en faire une variante.</li>
 *   <li>Supprimer une question qui n'est dans aucun test la supprime ; sinon elle est archivée.</li>
 *   <li>Administrateur et recruteurs modifient ; un manager consulte.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class TestQuestionService {

    static final int MIN_OPTIONS = 2;

    private final TestQuestionRepository questionRepository;
    private final OnlineTestRepository testRepository;
    private final TestAttemptRepository attemptRepository;
    private final CompanyRepository companyRepository;
    private final UserRepository userRepository;

    // =================== Lecture ===================

    @Transactional(readOnly = true)
    public List<TestQuestionResponse> list(Actor actor, boolean includeArchived, String category, TestQuestionType type) {
        List<TestQuestion> questions = includeArchived
                ? questionRepository.findByCompanyIdOrderByCreatedAtDesc(actor.companyId())
                : questionRepository.findByCompanyIdAndArchivedFalseOrderByCreatedAtDesc(actor.companyId());
        String wanted = clean(category);
        Usage usage = usage(actor.companyId());
        return questions.stream()
                .filter(q -> wanted == null || wanted.equalsIgnoreCase(q.getCategory()))
                .filter(q -> type == null || q.getQuestionType() == type)
                .map(q -> toResponse(q, usage))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<String> categories(Actor actor) {
        return questionRepository.findCategories(actor.companyId());
    }

    @Transactional(readOnly = true)
    public TestQuestionResponse get(Actor actor, Long id) {
        return toResponse(find(actor, id), usage(actor.companyId()));
    }

    // =================== Écriture ===================

    @Transactional
    public TestQuestionResponse create(Actor actor, TestQuestionRequest req) {
        ensureCanEdit(actor);
        TestQuestion q = new TestQuestion();
        q.setCompany(companyRepository.getReferenceById(actor.companyId()));
        q.setCreatedBy(userRepository.getReferenceById(actor.userId()));
        apply(q, req);
        return toResponse(questionRepository.saveAndFlush(q), usage(actor.companyId()));
    }

    @Transactional
    public TestQuestionResponse update(Actor actor, Long id, TestQuestionRequest req) {
        ensureCanEdit(actor);
        TestQuestion q = find(actor, id);
        if (q.isArchived()) {
            throw new BusinessException("Restaurez d'abord cette question pour la modifier");
        }
        if (attemptRepository.existsForQuestion(q.getId())) {
            throw new BusinessException("Cette question fait partie d'un test déjà envoyé à un candidat : "
                    + "dupliquez-la pour en créer une variante");
        }
        q.getOptions().clear();
        questionRepository.flush();                       // supprime les anciens choix avant d'ajouter les nouveaux
        apply(q, req);
        return toResponse(questionRepository.saveAndFlush(q), usage(actor.companyId()));
    }

    /** Copie modifiable d'une question (utile quand l'originale est verrouillée). */
    @Transactional
    public TestQuestionResponse duplicate(Actor actor, Long id) {
        ensureCanEdit(actor);
        TestQuestion source = find(actor, id);
        TestQuestion q = new TestQuestion();
        q.setCompany(source.getCompany());
        q.setCreatedBy(userRepository.getReferenceById(actor.userId()));
        q.setQuestionType(source.getQuestionType());
        q.setStatement(source.getStatement());
        q.setPoints(source.getPoints());
        q.setCategory(source.getCategory());
        for (TestQuestionOption o : source.getOptions()) {
            addOption(q, o.getLabel(), o.isCorrect());
        }
        return toResponse(questionRepository.saveAndFlush(q), usage(actor.companyId()));
    }

    /** Question dans aucun test : supprimée. Sinon : archivée (les tests et résultats restent lisibles). */
    @Transactional
    public void remove(Actor actor, Long id) {
        ensureCanEdit(actor);
        TestQuestion q = find(actor, id);
        if (testRepository.countByQuestionId(q.getId()) > 0) {
            q.setArchived(true);
        } else {
            questionRepository.delete(q);
        }
    }

    @Transactional
    public TestQuestionResponse restore(Actor actor, Long id) {
        ensureCanEdit(actor);
        TestQuestion q = find(actor, id);
        q.setArchived(false);
        return toResponse(questionRepository.saveAndFlush(q), usage(actor.companyId()));
    }

    // =================== Utilisé par les tests ===================

    /** Utilisation des questions de l'entreprise, calculée en deux requêtes pour toute une liste. */
    Usage usage(Long companyId) {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : testRepository.countUsageByQuestion(companyId)) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return new Usage(counts, attemptRepository.findLockedQuestionIds(companyId));
    }

    record Usage(Map<Long, Long> testsByQuestion, Set<Long> lockedQuestionIds) {}

    static TestQuestionResponse toResponse(TestQuestion q, Usage usage) {
        List<TestOptionResponse> options = q.getOptions().stream()
                .map(o -> new TestOptionResponse(o.getId(), o.getLabel(), o.isCorrect()))
                .toList();
        return new TestQuestionResponse(q.getId(), q.getQuestionType(), q.getStatement(), q.getPoints(),
                q.getCategory(), q.isArchived(), usage.testsByQuestion().getOrDefault(q.getId(), 0L),
                usage.lockedQuestionIds().contains(q.getId()), options, q.getCreatedAt(), q.getUpdatedAt());
    }

    static void ensureCanEdit(Actor actor) {
        if (actor.isManager()) {
            throw new ForbiddenActionException("Seuls l'administrateur et les recruteurs peuvent modifier les tests");
        }
    }

    // =================== Outils ===================

    private static void apply(TestQuestion q, TestQuestionRequest req) {
        q.setQuestionType(req.type());
        q.setStatement(req.statement().trim());
        q.setPoints(req.points());
        q.setCategory(clean(req.category()));
        if (!req.type().isChoice()) return;               // question ouverte ou code : pas de choix

        List<TestOptionRequest> options = req.options() == null ? List.of() : req.options();
        if (options.size() < MIN_OPTIONS) {
            throw new BusinessException("Un QCM doit proposer au moins " + MIN_OPTIONS + " choix");
        }
        long correct = options.stream().filter(TestOptionRequest::correct).count();
        if (req.type() == TestQuestionType.QCM_UNIQUE && correct != 1) {
            throw new BusinessException("Un QCM à réponse unique doit avoir exactement une bonne réponse");
        }
        if (req.type() == TestQuestionType.QCM_MULTIPLE && correct < 1) {
            throw new BusinessException("Cochez au moins une bonne réponse");
        }
        if (correct == options.size() && req.type() == TestQuestionType.QCM_MULTIPLE) {
            throw new BusinessException("Au moins un choix doit être faux, sinon la question ne départage personne");
        }
        long distinct = options.stream().map(o -> o.label().trim().toLowerCase()).distinct().count();
        if (distinct != options.size()) {
            throw new BusinessException("Deux choix ont le même libellé");
        }
        for (TestOptionRequest o : options) {
            addOption(q, o.label().trim(), o.correct());
        }
    }

    private static void addOption(TestQuestion q, String label, boolean correct) {
        TestQuestionOption o = new TestQuestionOption();
        o.setQuestion(q);
        o.setLabel(label);
        o.setCorrect(correct);
        o.setSortOrder(q.getOptions().size());
        q.getOptions().add(o);
    }

    private TestQuestion find(Actor actor, Long id) {
        return questionRepository.findByIdAndCompanyId(id, actor.companyId())
                .orElseThrow(() -> new ResourceNotFoundException("Question introuvable"));
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
