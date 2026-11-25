package platform.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.entities.Interview;
import platform.enums.InterviewStatus;
import platform.repositories.InterviewRepository;

import java.time.LocalDateTime;

/**
 * Rappels automatiques des entretiens (6.7) : 24 h et 1 h avant, au candidat et aux participants.
 * <ul>
 *   <li>Seuls les entretiens proposés, confirmés ou reportés sont concernés.</li>
 *   <li>Un rappel en retard (serveur arrêté) n'est envoyé que s'il reste utile :
 *       celui de 24 h seulement plus d'une heure avant le début, celui de 1 h avant le début.</li>
 *   <li>Chaque rappel est réservé par une mise à jour conditionnelle : il ne part jamais deux fois.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InterviewReminderService {

    private final InterviewRepository interviewRepository;
    private final InterviewMailer mailer;
    private final AppClock clock;

    @Transactional
    public int sendDueReminders() {
        LocalDateTime now = clock.now();
        int sent = 0;

        // 1 h avant (traité d'abord : il rend inutile un rappel 24 h encore en attente)
        for (Interview i : interviewRepository.findDue1h(InterviewStatus.ACTIVE, now, now.plusHours(1))) {
            if (interviewRepository.claim1h(i.getId(), now) == 1) {
                mailer.sendReminder(i, true);
                sent++;
            }
        }
        // 24 h avant, si l'entretien commence dans plus d'une heure
        for (Interview i : interviewRepository.findDue24h(InterviewStatus.ACTIVE, now.plusHours(1), now.plusHours(24))) {
            if (interviewRepository.claim24h(i.getId(), now) == 1) {
                mailer.sendReminder(i, false);
                sent++;
            }
        }
        if (sent > 0) {
            log.info("{} rappel(s) d'entretien envoyé(s)", sent);
        }
        return sent;
    }
}
