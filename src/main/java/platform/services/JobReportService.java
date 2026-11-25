package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.request.JobReportRequest;
import platform.entities.Job;
import platform.entities.JobReport;
import platform.exception.BusinessException;
import platform.repositories.JobReportRepository;
import platform.repositories.UserRepository;

import java.time.LocalDateTime;

/**
 * Signalement d'une offre publique (10.3), sans compte obligatoire.
 * <ul>
 *   <li>Anti-abus : {@value #MAX_PER_HOUR} signalements par heure et par adresse, une seule fois par offre en 24 h.</li>
 *   <li>Seule l'empreinte SHA-256 de l'adresse IP est conservée, jamais l'adresse elle-même.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class JobReportService {

    static final int MAX_PER_HOUR = 5;

    private final JobReportRepository reportRepository;
    private final PublicJobService publicJobService;
    private final UserRepository userRepository;
    private final AppClock clock;

    @Transactional
    public void report(Long jobId, JobReportRequest req, String remoteAddress, Long userId) {
        Job job = publicJobService.findVisible(jobId);                   // 404 si l'offre n'est pas publique
        LocalDateTime now = clock.now();
        String ipHash = remoteAddress == null ? null : SecureTokens.sha256("report:" + remoteAddress);
        // doublon : par compte si la personne est connectée (plusieurs personnes peuvent partager une adresse), sinon par adresse
        boolean already = userId != null
                ? reportRepository.existsByJobIdAndReporterIdAndCreatedAtAfter(job.getId(), userId, now.minusHours(24))
                : ipHash != null && reportRepository.existsByJobIdAndReporterIpHashAndCreatedAtAfter(job.getId(), ipHash, now.minusHours(24));
        if (already) {
            throw new BusinessException("Vous avez déjà signalé cette offre : la modération va l'examiner.");
        }
        if (ipHash != null && reportRepository.countByReporterIpHashAndCreatedAtAfter(ipHash, now.minusHours(1)) >= MAX_PER_HOUR) {
            throw new BusinessException("Trop de signalements en peu de temps : réessayez plus tard.");
        }
        JobReport r = new JobReport();
        r.setJob(job);
        r.setReason(req.reason());
        r.setComment(req.comment() == null || req.comment().isBlank() ? null : req.comment().trim());
        r.setReporterIpHash(ipHash);
        if (userId != null) r.setReporter(userRepository.getReferenceById(userId));
        r.setCreatedAt(now);
        reportRepository.save(r);
    }
}
