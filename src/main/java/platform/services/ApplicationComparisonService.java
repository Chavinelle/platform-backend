package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.response.ApplicationComparison;
import platform.entities.Application;
import platform.entities.CandidateProfile;
import platform.entities.Evaluation;
import platform.entities.EvaluationScore;
import platform.entities.Job;
import platform.entities.TestAttempt;
import platform.enums.EvaluationStatus;
import platform.enums.InterviewOpinion;
import platform.enums.InterviewStatus;
import platform.enums.TestAttemptStatus;
import platform.exception.BusinessException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.ApplicationRepository;
import platform.repositories.EvaluationRepository;
import platform.repositories.InterviewRepository;
import platform.repositories.TestAttemptRepository;
import platform.security.Actor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Comparaison côte à côte de 2 à 4 candidats d'une offre (7.8).
 * RG10 s'applique candidat par candidat : un évaluateur ne voit le score global, les moyennes par critère
 * et les avis d'un candidat qu'après avoir soumis sa propre évaluation de ce candidat.
 * Les résultats aux tests (objectifs) et les informations de suivi restent visibles.
 */
@Service
@RequiredArgsConstructor
public class ApplicationComparisonService {

    static final int MIN = 2;
    static final int MAX = 4;

    private final RecruiterApplicationService applications;
    private final ApplicationRepository applicationRepository;
    private final EvaluationRepository evaluationRepository;
    private final TestAttemptRepository attemptRepository;
    private final InterviewRepository interviewRepository;

    @Transactional(readOnly = true)
    public ApplicationComparison compare(Actor actor, Long jobId, List<Long> requestedIds) {
        Job job = applications.findJob(actor, jobId);
        List<Long> ids = new ArrayList<>(new LinkedHashSet<>(requestedIds == null ? List.of() : requestedIds));
        if (ids.size() < MIN || ids.size() > MAX) {
            throw new BusinessException("Choisissez de " + MIN + " à " + MAX + " candidats à comparer");
        }
        Map<Long, Application> byId = applicationRepository.findAllById(ids).stream()
                .filter(a -> a.getJob().getId().equals(job.getId()))
                .collect(Collectors.toMap(Application::getId, Function.identity()));
        if (byId.size() != ids.size()) {
            throw new ResourceNotFoundException("Une des candidatures est introuvable pour cette offre");
        }

        Set<Long> visible = applications.scoreVisible(actor, job, ids);
        Map<Long, List<Evaluation>> submitted = evaluationRepository.findByApplicationIdInOrderByCreatedAtAsc(ids).stream()
                .filter(e -> e.getStatus() == EvaluationStatus.SOUMISE)
                .collect(Collectors.groupingBy(e -> e.getApplication().getId()));

        // critères : ceux des évaluations visibles, dans l'ordre d'apparition
        List<String> criteria = ids.stream()
                .filter(visible::contains)
                .flatMap(id -> submitted.getOrDefault(id, List.of()).stream())
                .flatMap(e -> e.getScores().stream())
                .map(EvaluationScore::getLabel)
                .distinct()
                .toList();

        List<ApplicationComparison.Candidate> candidates = ids.stream()
                .map(id -> toCandidate(byId.get(id), visible.contains(id), submitted.getOrDefault(id, List.of()), criteria))
                .toList();
        return new ApplicationComparison(job.getId(), job.getTitle(), criteria, candidates);
    }

    private ApplicationComparison.Candidate toCandidate(Application a, boolean visible, List<Evaluation> submitted,
                                                        List<String> criteria) {
        CandidateProfile c = a.getCandidate();
        int interviewsDone = (int) interviewRepository.findByApplicationIdOrderByStartsAtAsc(a.getId()).stream()
                .filter(i -> i.getStatus() == InterviewStatus.REALISE)
                .count();

        List<BigDecimal> averages = visible ? criteria.stream().map(label -> average(submitted, label)).toList() : List.of();
        Map<InterviewOpinion, Long> opinions = new LinkedHashMap<>();
        if (visible) {
            Map<InterviewOpinion, Long> counts = new EnumMap<>(InterviewOpinion.class);
            submitted.stream().map(Evaluation::getOpinion).filter(Objects::nonNull)
                    .forEach(o -> counts.merge(o, 1L, Long::sum));
            for (InterviewOpinion o : InterviewOpinion.values()) opinions.put(o, counts.getOrDefault(o, 0L));
        }

        return new ApplicationComparison.Candidate(
                a.getId(), c.getFirstName() + " " + c.getLastName(), c.getHeadline(), a.getStatus(),
                a.getStage() == null ? null : a.getStage().getName(),
                a.getRating() == null ? null : a.getRating().intValue(),
                new ArrayList<>(a.getTags()), a.getAppliedAt(), interviewsDone,
                visible, submitted.size(), visible ? a.getScore() : null,
                averages, opinions, tests(a.getId()));
    }

    /** Moyenne des notes (sur 5) d'un critère, sur les évaluations soumises ; null s'il n'a pas été noté. */
    private static BigDecimal average(List<Evaluation> submitted, String label) {
        List<Short> notes = submitted.stream()
                .flatMap(e -> e.getScores().stream())
                .filter(s -> s.getLabel().equals(label) && s.getScore() != null)
                .map(EvaluationScore::getScore)
                .toList();
        if (notes.isEmpty()) return null;
        int sum = notes.stream().mapToInt(Short::intValue).sum();
        return BigDecimal.valueOf(sum).divide(BigDecimal.valueOf(notes.size()), 2, RoundingMode.HALF_UP);
    }

    /** Par test : meilleur score corrigé, sinon l'état du dernier envoi. */
    private List<ApplicationComparison.TestResult> tests(Long applicationId) {
        Map<Long, List<TestAttempt>> byTest = attemptRepository.findByApplicationIdOrderByCreatedAtDesc(applicationId).stream()
                .collect(Collectors.groupingBy(t -> t.getTest().getId(), LinkedHashMap::new, Collectors.toList()));
        return byTest.values().stream().map(attempts -> {
            TestAttempt best = attempts.stream()
                    .filter(t -> t.getStatus() == TestAttemptStatus.CORRIGE && t.getScorePercent() != null)
                    .max(Comparator.comparing(TestAttempt::getScorePercent))
                    .orElse(attempts.get(0));                        // le plus récent
            return new ApplicationComparison.TestResult(best.getTest().getId(), best.getTest().getTitle(),
                    best.getStatus(), best.getStatus() == TestAttemptStatus.CORRIGE ? best.getScorePercent() : null);
        }).sorted(Comparator.comparing(ApplicationComparison.TestResult::testTitle, String.CASE_INSENSITIVE_ORDER)).toList();
    }
}
