package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import platform.dto.response.CandidateMessageResponse;
import platform.entities.Application;
import platform.entities.Job;
import platform.enums.EmailTemplateType;

import java.util.Map;

/**
 * Message envoyé au candidat lors d'une décision : rejet (RG6) ou embauche.
 * Le texte proposé vient du modèle de l'entreprise (8.3 : « Réponse négative » ou « Annonce d'embauche »), ou du texte par défaut ;
 * le recruteur peut encore le modifier avant l'envoi.
 * Variables remplacées pour chaque candidat : {prenom} (ou {prénom}), {nom}, {poste}, {entreprise}.
 */
@Service
@RequiredArgsConstructor
public class RejectionMessageService {

    private final EmailService emailService;
    private final EmailTemplateService templates;

    /** Message prêt à envoyer à un candidat précis (variables remplacées). */
    public CandidateMessageResponse defaultMessage(Application a) {
        return defaultMessage(a, EmailTemplateType.REJET);
    }

    public CandidateMessageResponse defaultMessage(Application a, EmailTemplateType type) {
        EmailTemplateService.Rendered r = templates.render(type, a, Map.of());
        return new CandidateMessageResponse(a.getCandidate().getUser().getEmail(), r.subject(), r.body());
    }

    /** Modèle pour un envoi groupé : {prenom} et {nom} restent visibles, ils seront remplacés pour chacun. */
    public CandidateMessageResponse defaultTemplate(Job job) {
        Map<String, String> jobValues = Map.of("poste", job.getTitle(), "entreprise", job.getCompany().getName());
        EmailTemplateService.Template t = templates.raw(EmailTemplateType.REJET, job.getCompany().getId());
        return new CandidateMessageResponse(null, EmailTemplateService.fill(t.subject(), jobValues),
                EmailTemplateService.fill(t.body(), jobValues));
    }

    public String render(String body, Application a) {
        return EmailTemplateService.fill(body, EmailTemplateService.common(a));
    }

    /** Texte du modèle de l'entreprise, variables non remplacées. */
    public String defaultBody(Job job) {
        return defaultBody(job, EmailTemplateType.REJET);
    }

    public String defaultBody(Job job, EmailTemplateType type) {
        return templates.raw(type, job.getCompany().getId()).body();
    }

    /**
     * L'e-mail part seulement si la transaction est validée :
     * un rejet annulé (erreur, conflit) n'envoie jamais de message.
     */
    public void sendAfterCommit(Application a, String body) {
        sendAfterCommit(a, body, EmailTemplateType.REJET);
    }

    public void sendAfterCommit(Application a, String body, EmailTemplateType type) {
        String to = a.getCandidate().getUser().getEmail();
        String subject = EmailTemplateService.fill(templates.raw(type, a.getJob().getCompany().getId()).subject(),
                EmailTemplateService.common(a));
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                emailService.send(to, subject, body);
            }
        });
    }
}
