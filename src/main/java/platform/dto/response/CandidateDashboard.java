package platform.dto.response;

import platform.enums.InterviewStatus;
import platform.enums.InterviewType;
import platform.enums.TestAttemptStatus;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Tableau de bord du candidat (9.5). Rien d'interne (RG7) : ni note, ni évaluation, ni score, ni motif de rejet.
 */
public record CandidateDashboard(
        Counts counts, int profileCompletion, List<UpcomingInterview> upcomingInterviews,
        List<PendingTest> pendingTests, long unreadMessages, List<UnreadThread> unreadThreads,
        List<Activity> recentActivity) {

    public record Counts(long total, long active, long hired, long notRetained, long withdrawn) {}

    /** {@code needsAnswer} : le candidat n'a pas encore confirmé ce créneau. */
    public record UpcomingInterview(Long interviewId, Long applicationId, String jobTitle, String companyName,
                                    LocalDateTime startsAt, int durationMinutes, InterviewType type,
                                    InterviewStatus status, boolean needsAnswer) {}

    /** Le lien du test n'est que dans l'e-mail reçu (jeton jamais stocké en clair). */
    public record PendingTest(Long applicationId, String jobTitle, String companyName, String testTitle,
                              TestAttemptStatus status, LocalDateTime deadline, LocalDateTime mustFinishBy) {}

    public record UnreadThread(Long applicationId, String jobTitle, String companyName, long count) {}

    public record Activity(Long applicationId, String jobTitle, String companyName, String label, LocalDateTime at) {}
}
