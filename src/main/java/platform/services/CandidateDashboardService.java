package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.response.CandidateDashboard;
import platform.dto.response.CandidateDashboard.*;
import platform.entities.Application;
import platform.entities.CandidateProfile;
import platform.entities.Interview;
import platform.entities.TestAttempt;
import platform.enums.ApplicationStatus;
import platform.enums.InterviewStatus;
import platform.enums.TestAttemptStatus;
import platform.exception.ResourceNotFoundException;
import platform.repositories.ApplicationHistoryRepository;
import platform.repositories.ApplicationMessageRepository;
import platform.repositories.ApplicationRepository;
import platform.repositories.CandidateProfileRepository;
import platform.repositories.InterviewRepository;
import platform.repositories.TestAttemptRepository;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Tableau de bord du candidat connecté (9.5) : uniquement ses propres données, sans rien d'interne (RG7).
 */
@Service
@RequiredArgsConstructor
public class CandidateDashboardService {

    static final int UPCOMING_DAYS = 60;
    static final int MAX_ITEMS = 5;

    private final CandidateProfileRepository profileRepository;
    private final ApplicationRepository applicationRepository;
    private final ApplicationHistoryRepository historyRepository;
    private final InterviewRepository interviewRepository;
    private final TestAttemptRepository attemptRepository;
    private final ApplicationMessageRepository messageRepository;
    private final ProfileCompletionService completion;
    private final AppClock clock;

    @Transactional(readOnly = true)
    public CandidateDashboard get(Long userId) {
        CandidateProfile profile = profileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profil candidat introuvable"));
        LocalDateTime now = clock.now();

        List<Application> apps = applicationRepository.findByCandidateIdOrderByAppliedAtDesc(profile.getId());
        Map<Long, Application> byId = apps.stream().collect(Collectors.toMap(Application::getId, Function.identity()));
        Map<ApplicationStatus, Long> byStatus = apps.stream().collect(Collectors.groupingBy(Application::getStatus, Collectors.counting()));
        Counts counts = new Counts(apps.size(),
                byStatus.getOrDefault(ApplicationStatus.RECUE, 0L) + byStatus.getOrDefault(ApplicationStatus.EN_COURS, 0L),
                byStatus.getOrDefault(ApplicationStatus.EMBAUCHEE, 0L),
                byStatus.getOrDefault(ApplicationStatus.REJETEE, 0L),
                byStatus.getOrDefault(ApplicationStatus.RETIREE, 0L));

        // ---- prochains entretiens (encore actifs, pas encore commencés) ----
        List<UpcomingInterview> interviews = interviewRepository.findForCandidate(profile.getId(), now, now.plusDays(UPCOMING_DAYS))
                .stream()
                .filter(i -> i.getStatus().isActive() && i.getStartsAt().isAfter(now))
                .limit(MAX_ITEMS)
                .map(i -> toUpcoming(i))
                .toList();

        // ---- tests à passer : envoyés et encore ouverts, ou commencés et pas encore terminés ----
        List<PendingTest> tests = attemptRepository.findByApplicationCandidateIdAndStatusInOrderByDeadlineAsc(profile.getId(),
                        EnumSet.of(TestAttemptStatus.ENVOYE, TestAttemptStatus.COMMENCE)).stream()
                .filter(t -> t.getStatus() == TestAttemptStatus.ENVOYE ? t.getDeadline().isAfter(now)
                        : t.getMustFinishBy() != null && t.getMustFinishBy().isAfter(now))
                .map(CandidateDashboardService::toPending)
                .toList();

        // ---- messages non lus de l'entreprise ----
        List<UnreadThread> threads = messageRepository.countUnreadForCandidate(profile.getId()).stream()
                .map(r -> {
                    Application a = byId.get((Long) r[0]);
                    return a == null ? null : new UnreadThread(a.getId(), a.getJob().getTitle(), a.getJob().getCompany().getName(), (Long) r[1]);
                })
                .filter(java.util.Objects::nonNull)
                .toList();
        long unread = threads.stream().mapToLong(UnreadThread::count).sum();

        // ---- dernières évolutions (même texte que l'historique du candidat : rien d'interne) ----
        List<Activity> activity = historyRepository.findTop5ByApplicationCandidateIdOrderByCreatedAtDescIdDesc(profile.getId()).stream()
                .map(h -> new Activity(h.getApplication().getId(), h.getApplication().getJob().getTitle(),
                        h.getApplication().getJob().getCompany().getName(), MyApplicationService.label(h), h.getCreatedAt()))
                .toList();

        return new CandidateDashboard(counts, completion.compute(userId).percentage(), interviews, tests, unread, threads, activity);
    }

    private static UpcomingInterview toUpcoming(Interview i) {
        Application a = i.getApplication();
        boolean needsAnswer = i.getCandidateResponse() == null || i.getStatus() == InterviewStatus.REPORTE;
        return new UpcomingInterview(i.getId(), a.getId(), a.getJob().getTitle(), a.getJob().getCompany().getName(),
                i.getStartsAt(), i.getDurationMinutes(), i.getInterviewType(), i.getStatus(),
                needsAnswer && i.getStatus() != InterviewStatus.CONFIRME);
    }

    private static PendingTest toPending(TestAttempt t) {
        Application a = t.getApplication();
        return new PendingTest(a.getId(), a.getJob().getTitle(), a.getJob().getCompany().getName(), t.getTest().getTitle(),
                t.getStatus(), t.getDeadline(), t.getMustFinishBy());
    }
}
