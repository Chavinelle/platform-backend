package platform.services;

import platform.configs.Branding;
import platform.enums.AuditAction;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import platform.configs.AppClock;
import platform.dto.request.ModerationRequest;
import platform.dto.response.JobReportGroup;
import platform.entities.Job;
import platform.entities.JobReport;
import platform.entities.User;
import platform.enums.JobReportStatus;
import platform.exception.BusinessException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.JobReportRepository;
import platform.repositories.JobRepository;
import platform.repositories.UserRepository;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;

/**
 * Modération des offres par le super administrateur (10.3).
 * <ul>
 *   <li>Classer : les signalements ouverts de l'offre sont classés sans suite.</li>
 *   <li>Retirer : l'offre disparaît du public, l'entreprise ne peut plus la republier ; motif obligatoire,
 *       envoyé par e-mail à l'auteur de l'offre et aux administrateurs de l'entreprise.</li>
 *   <li>Rétablir : le retrait est levé (l'offre redevient visible si elle est publiée).</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class ModerationService {

    private final JobReportRepository reportRepository;
    private final AuditService audit;
    private final JobRepository jobRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final AppClock clock;

    /** {@code open} : seulement les offres avec des signalements à traiter ; sinon tout l'historique. */
    @Transactional(readOnly = true)
    public List<JobReportGroup> list(boolean open) {
        EnumSet<JobReportStatus> statuses = open ? EnumSet.of(JobReportStatus.OUVERT) : EnumSet.allOf(JobReportStatus.class);
        return reportRepository.findJobIdsWithStatus(statuses).stream()
                .map(id -> group(jobRepository.findById(id).orElseThrow()))
                .toList();
    }

    @Transactional
    public JobReportGroup moderate(Long adminId, Long jobId, ModerationRequest req) {
        Job job = jobRepository.findById(jobId).orElseThrow(() -> new ResourceNotFoundException("Offre introuvable"));
        String reason = req.reason() == null || req.reason().isBlank() ? null : req.reason().trim();
        LocalDateTime now = clock.now();
        User admin = userRepository.getReferenceById(adminId);
        switch (req.action()) {
            case CLASSER -> {
                List<JobReport> open = reportRepository.findByJobIdAndStatus(jobId, JobReportStatus.OUVERT);
                if (open.isEmpty()) throw new BusinessException("Aucun signalement à classer pour cette offre");
                close(open, JobReportStatus.CLASSE, admin, now);
            }
            case RETIRER -> {
                if (job.getModeratedAt() != null) throw new BusinessException("Cette offre est déjà retirée");
                if (reason == null) throw new BusinessException("Indiquez le motif : il sera communiqué à l'entreprise");
                job.setModeratedAt(now);
                job.setModerationReason(reason);
                close(reportRepository.findByJobIdAndStatus(jobId, JobReportStatus.OUVERT), JobReportStatus.RETENU, admin, now);
                notifyCompany(job, "Offre retirée par la modération : " + job.getTitle(), """
                        Votre offre « %s » a été retirée par l'administrateur de la plateforme : elle n'est plus visible
                        et ne peut pas être republiée.

                        Motif : %s

                        Pour toute question, répondez à cet e-mail ou contactez l'administrateur de la plateforme.""".formatted(job.getTitle(), reason));
            }
            case RETABLIR -> {
                if (job.getModeratedAt() == null) throw new BusinessException("Cette offre n'est pas retirée");
                job.setModeratedAt(null);
                job.setModerationReason(null);
                notifyCompany(job, "Retrait levé : " + job.getTitle(), """
                        Le retrait de votre offre « %s » est levé : vous pouvez de nouveau la publier.""".formatted(job.getTitle()));
            }
        }
        audit.record(AuditAction.MODERATION, "JOB", job.getId(), job.getCompany().getId(),
                req.action() + (reason == null ? "" : " : " + reason));
        jobRepository.flush();
        return group(job);
    }

    // =================== Outils ===================

    private static void close(List<JobReport> reports, JobReportStatus status, User admin, LocalDateTime now) {
        for (JobReport r : reports) {
            r.setStatus(status);
            r.setHandledBy(admin);
            r.setHandledAt(now);
        }
    }

    private void notifyCompany(Job job, String subject, String text) {
        java.util.Set<String> to = new java.util.LinkedHashSet<>();
        if (job.getCreatedBy() != null) to.add(job.getCreatedBy().getEmail());
        userRepository.findByCompanyIdOrderByCreatedAtAsc(job.getCompany().getId()).stream()
                .filter(u -> "ADMIN_ENTREPRISE".equals(u.getRole().getName()))
                .forEach(u -> to.add(u.getEmail()));
        String body = "Bonjour,\n\n" + text + "\n\n" + Branding.SIGNATURE;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                to.forEach(address -> emailService.send(address, subject, body));
            }
        });
    }

    private JobReportGroup group(Job job) {
        List<JobReport> reports = reportRepository.findByJobIdOrderByCreatedAtDesc(job.getId());
        return new JobReportGroup(job.getId(), job.getTitle(), job.getCompany().getId(), job.getCompany().getName(),
                job.getStatus(), job.getModeratedAt(), job.getModerationReason(),
                reports.stream().filter(r -> r.getStatus() == JobReportStatus.OUVERT).count(),
                reports.stream().map(r -> new JobReportGroup.Report(r.getId(), r.getReason(), r.getComment(), r.getStatus(),
                        r.getReporter() != null, r.getCreatedAt())).toList());
    }
}
