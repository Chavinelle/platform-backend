package platform.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.enums.JobStatus;
import platform.repositories.JobRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.EnumSet;

@Slf4j
@Service
@RequiredArgsConstructor
public class JobExpirationService {

    private final JobRepository jobRepository;

    @Value("${platform.timezone:}")
    private String timezone;

    @Transactional
    public int closeExpiredJobs() {
        ZoneId zone = timezone == null || timezone.isBlank() ? ZoneId.systemDefault() : ZoneId.of(timezone);
        LocalDate today = LocalDate.now(zone);
        LocalDateTime now = LocalDateTime.now(zone);

        int closed = jobRepository.closeExpired(
                JobStatus.CLOTUREE, EnumSet.of(JobStatus.PUBLIEE, JobStatus.SUSPENDUE), today, now);

        if (closed > 0) {
            log.info("{} offre(s) clôturée(s) automatiquement (date limite dépassée)", closed);
        }
        return closed;
    }
}