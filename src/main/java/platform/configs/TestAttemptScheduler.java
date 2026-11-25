package platform.configs;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import platform.services.PublicTestService;

/**
 * Clôt les tests dont le temps est écoulé (candidat parti sans remettre) et expire les liens non utilisés.
 * Le passage est de toute façon mis à jour dès qu'on le consulte : cette tâche tient la fiche recruteur à jour.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "platform.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class TestAttemptScheduler {

    private final PublicTestService service;

    @Scheduled(cron = "${platform.tests.close-cron:0 */5 * * * *}", zone = "${platform.timezone:}")
    public void run() {
        try {
            int closed = service.closeOverdue();
            if (closed > 0) log.info("{} passage(s) de test clos ou expiré(s)", closed);
        } catch (Exception e) {
            log.error("Échec de la clôture des tests", e);       // la tâche ne doit jamais arrêter l'application
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void runAtStartup() {
        run();
    }
}
