package platform.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import platform.services.JobExpirationService;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "platform.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class JobExpirationScheduler {

    private final JobExpirationService service;

    @Scheduled(cron = "${platform.jobs.expiration-cron:0 5 0 * * *}", zone = "${platform.timezone:}")
    public void run() {
        try {
            service.closeExpiredJobs();
        } catch (Exception e) {
            log.error("Échec de la clôture automatique des offres expirées", e);    // la tâche ne doit jamais arrêter l'application
        }
    }

    /** Rattrapage au démarrage, si le serveur était éteint à l'heure prévue. */
    @EventListener(ApplicationReadyEvent.class)
    public void runAtStartup() {
        run();
    }
}