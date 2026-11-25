package platform.configs;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import platform.services.TalentPoolService;

/** Suppression quotidienne des entrées du vivier sans activité depuis 24 mois (RGPD). */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "platform.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class TalentPoolExpiryScheduler {

    private final TalentPoolService service;

    @Scheduled(cron = "${platform.talent-pool.expiry-cron:0 45 3 * * *}", zone = "${platform.timezone:}")
    public void run() {
        try {
            service.purgeExpired();
        } catch (Exception e) {
            log.error("Échec de la purge du vivier de talents", e);
        }
    }
}
