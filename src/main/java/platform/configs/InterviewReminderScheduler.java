package platform.configs;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import platform.services.InterviewReminderService;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "platform.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class InterviewReminderScheduler {

    private final InterviewReminderService service;

    /** Toutes les 5 minutes : un rappel « 1 h avant » part au plus 5 minutes en retard. */
    @Scheduled(cron = "${platform.interviews.reminder-cron:0 */5 * * * *}", zone = "${platform.timezone:}")
    public void run() {
        try {
            service.sendDueReminders();
        } catch (Exception e) {
            log.error("Échec de l'envoi des rappels d'entretien", e);   // la tâche ne doit jamais arrêter l'application
        }
    }

    /** Rattrapage au démarrage, si le serveur était éteint. */
    @EventListener(ApplicationReadyEvent.class)
    public void runAtStartup() {
        run();
    }
}
