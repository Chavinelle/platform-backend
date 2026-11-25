package platform.configs;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import platform.services.AuditQueryService;

/** Purge quotidienne du journal d'audit (conservation : 12 mois). */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "platform.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class AuditPurgeScheduler {

    private final AuditQueryService service;

    @Scheduled(cron = "${platform.audit.purge-cron:0 30 3 * * *}", zone = "${platform.timezone:}")
    public void run() {
        try {
            service.purge();
        } catch (Exception e) {
            log.error("Échec de la purge du journal d'audit", e);
        }
    }
}
