package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import platform.configs.AppClock;
import platform.entities.CandidateProfile;
import platform.entities.Interview;
import platform.entities.Job;
import platform.entities.User;
import platform.enums.EmailTemplateType;
import platform.enums.InterviewResponse;
import platform.enums.InterviewStatus;
import platform.enums.InterviewType;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * E-mails liés aux entretiens, avec le fichier d'agenda .ics en pièce jointe.
 * Tout est préparé dans la transaction (les données paresseuses y sont lisibles)
 * puis envoyé seulement après sa validation : un entretien refusé (conflit, erreur) n'envoie rien.
 */
@Service
@RequiredArgsConstructor
public class InterviewMailer {

    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("EEEE d MMMM yyyy 'à' HH:mm", Locale.FRENCH);

    private final EmailService emailService;
    private final AppClock clock;
    private final EmailTemplateService templates;

    @Value("${platform.frontend-url:http://localhost:4200}")
    private String frontendUrl;

    private record Mail(String to, String subject, String body, EmailService.Attachment ics) {}

    /** Ancien créneau, lu avant le report pour l'indiquer dans les e-mails. */
    public record Snapshot(String when) {}

    public Snapshot snapshot(Interview i) {
        return new Snapshot(i.getStartsAt().format(WHEN));
    }

    /** Invitation : au candidat et à chaque participant. */
    public void sendInvitations(Interview i) {
        Job job = i.getApplication().getJob();
        CandidateProfile c = i.getApplication().getCandidate();
        String company = job.getCompany().getName();
        List<Mail> mails = new ArrayList<>();

        // ---- candidat : modèle « Invitation à un entretien » de l'entreprise ----
        EmailTemplateService.Rendered invitation = templates.render(EmailTemplateType.ENTRETIEN_INVITATION,
                i.getApplication(), candidateValues(i, null));
        mails.add(new Mail(c.getUser().getEmail(), invitation.subject(), invitation.body(),
                ics(i, "Entretien – " + job.getTitle() + " (" + company + ")", candidateDescription(i))));

        // ---- participants (membres de l'entreprise) ----
        String candidateName = c.getFirstName() + " " + c.getLastName();
        String applicationLink = frontendUrl + "/recruteur/candidatures/" + i.getApplication().getId();
        EmailService.Attachment teamIcs = ics(i, "Entretien – " + candidateName + " – " + job.getTitle(),
                "Fiche candidature : " + applicationLink);
        for (User p : i.getParticipants()) {
            String body = """
                    Bonjour %s,

                    Vous participez à l'entretien de %s pour le poste « %s ».

                    %s
                    Fiche de la candidature : %s""".formatted(
                    p.getFirstName(), candidateName, job.getTitle(), details(i, false), applicationLink);
            mails.add(new Mail(p.getEmail(), "Entretien planifié – " + candidateName + " – " + job.getTitle(),
                    body, teamIcs));
        }
        sendAfterCommit(mails);
    }

    /**
     * Réponse du candidat : les participants sont prévenus.
     * En cas de refus, l'événement annulé (même UID, SEQUENCE +1) retire l'entretien des agendas,
     * celui du candidat compris.
     */
    public void sendCandidateResponse(Interview i) {
        Job job = i.getApplication().getJob();
        CandidateProfile c = i.getApplication().getCandidate();
        String company = job.getCompany().getName();
        String candidateName = c.getFirstName() + " " + c.getLastName();
        String applicationLink = frontendUrl + "/recruteur/candidatures/" + i.getApplication().getId();
        String when = i.getStartsAt().format(WHEN);
        boolean refused = i.getCandidateResponse() == InterviewResponse.REFUSE;

        String what = switch (i.getCandidateResponse()) {
            case ACCEPTE -> "a confirmé sa présence à l'entretien du " + when + ".";
            case REFUSE -> "a décliné l'entretien du " + when + ". L'entretien est annulé et le créneau libéré.";
            case AUTRE_CRENEAU -> "ne peut pas venir à l'entretien du " + when + " et propose un autre créneau : "
                    + i.getCandidateProposedAt().format(WHEN) + ".\nVous pouvez reporter l'entretien depuis la fiche.";
        };
        StringBuilder body = new StringBuilder().append(candidateName).append(' ').append(what).append('\n');
        if (i.getCandidateComment() != null) {
            body.append("\nCommentaire du candidat :\n").append(i.getCandidateComment()).append('\n');
        }
        body.append("\nFiche de la candidature : ").append(applicationLink);

        String subject = switch (i.getCandidateResponse()) {
            case ACCEPTE -> "Entretien confirmé – ";
            case REFUSE -> "Entretien décliné – ";
            case AUTRE_CRENEAU -> "Autre créneau proposé – ";
        } + candidateName + " – " + job.getTitle();

        EmailService.Attachment teamIcs = refused
                ? ics(i, "Entretien – " + candidateName + " – " + job.getTitle(), "Annulé : le candidat a décliné.", true)
                : null;
        List<Mail> mails = new ArrayList<>();
        for (User p : i.getParticipants()) {
            mails.add(new Mail(p.getEmail(), subject, "Bonjour " + p.getFirstName() + ",\n\n" + body, teamIcs));
        }
        if (refused) {
            String candidateBody = """
                    Bonjour %s,

                    Nous avons bien noté que vous déclinez l'entretien du %s pour le poste « %s ».
                    Le fichier joint retire cet entretien de votre agenda.

                    Cordialement,
                    L'équipe recrutement de %s""".formatted(c.getFirstName(), when, job.getTitle(), company);
            mails.add(new Mail(c.getUser().getEmail(), "Entretien annulé – " + job.getTitle() + " – " + company,
                    candidateBody, ics(i, "Entretien – " + job.getTitle() + " (" + company + ")", null, true)));
        }
        sendAfterCommit(mails);
    }

    /** Report : événement mis à jour pour tous, annulation pour les participants retirés. */
    public void sendRescheduled(Interview i, Snapshot before, Set<User> removed) {
        Job job = i.getApplication().getJob();
        CandidateProfile c = i.getApplication().getCandidate();
        String company = job.getCompany().getName();
        String candidateName = c.getFirstName() + " " + c.getLastName();
        String applicationLink = frontendUrl + "/recruteur/candidatures/" + i.getApplication().getId();
        List<Mail> mails = new ArrayList<>();

        EmailTemplateService.Rendered rescheduled = templates.render(EmailTemplateType.ENTRETIEN_REPORT,
                i.getApplication(), candidateValues(i, before.when()));
        mails.add(new Mail(c.getUser().getEmail(), rescheduled.subject(), rescheduled.body(),
                ics(i, "Entretien – " + job.getTitle() + " (" + company + ")", candidateDescription(i))));

        String teamSummary = "Entretien – " + candidateName + " – " + job.getTitle();
        EmailService.Attachment teamIcs = ics(i, teamSummary, "Fiche candidature : " + applicationLink);
        for (User p : i.getParticipants()) {
            String body = """
                    Bonjour %s,

                    L'entretien de %s pour le poste « %s », prévu le %s, est reporté.

                    %s
                    Fiche de la candidature : %s""".formatted(
                    p.getFirstName(), candidateName, job.getTitle(), before.when(), details(i, false), applicationLink);
            mails.add(new Mail(p.getEmail(), "Entretien reporté – " + candidateName + " – " + job.getTitle(), body, teamIcs));
        }
        EmailService.Attachment removedIcs = ics(i, teamSummary, null, true);
        for (User p : removed) {
            mails.add(new Mail(p.getEmail(), "Entretien – vous n'y participez plus – " + candidateName,
                    "Bonjour " + p.getFirstName() + ",\n\nVous ne participez plus à l'entretien de " + candidateName
                            + " (" + job.getTitle() + "), prévu le " + before.when()
                            + ".\nLe fichier joint le retire de votre agenda.", removedIcs));
        }
        sendAfterCommit(mails);
    }

    /** Changement d'équipe : invitation pour les personnes ajoutées, annulation pour les personnes retirées. */
    public void sendTeamChanged(Interview i, Set<User> added, Set<User> removed) {
        Job job = i.getApplication().getJob();
        CandidateProfile c = i.getApplication().getCandidate();
        String candidateName = c.getFirstName() + " " + c.getLastName();
        String applicationLink = frontendUrl + "/recruteur/candidatures/" + i.getApplication().getId();
        String teamSummary = "Entretien – " + candidateName + " – " + job.getTitle();
        String when = i.getStartsAt().format(WHEN);
        List<Mail> mails = new ArrayList<>();

        EmailService.Attachment teamIcs = ics(i, teamSummary, "Fiche candidature : " + applicationLink);
        for (User p : added) {
            String body = """
                    Bonjour %s,

                    Vous êtes ajouté·e à l'entretien de %s pour le poste « %s ».

                    %s
                    Fiche de la candidature : %s""".formatted(
                    p.getFirstName(), candidateName, job.getTitle(), details(i, false), applicationLink);
            mails.add(new Mail(p.getEmail(), "Entretien – vous y participez – " + candidateName + " – " + job.getTitle(),
                    body, teamIcs));
        }
        EmailService.Attachment removedIcs = ics(i, teamSummary, null, true);
        for (User p : removed) {
            mails.add(new Mail(p.getEmail(), "Entretien – vous n'y participez plus – " + candidateName,
                    "Bonjour " + p.getFirstName() + ",\n\nVous ne participez plus à l'entretien de " + candidateName
                            + " (" + job.getTitle() + "), prévu le " + when
                            + ".\nLe fichier joint le retire de votre agenda.", removedIcs));
        }
        sendAfterCommit(mails);
    }

    /** Annulation par l'entreprise ; le motif interne n'est jamais envoyé au candidat (RG7). */
    public void sendCancelled(Interview i, String candidateMessage) {
        Job job = i.getApplication().getJob();
        CandidateProfile c = i.getApplication().getCandidate();
        String company = job.getCompany().getName();
        String candidateName = c.getFirstName() + " " + c.getLastName();
        String when = i.getStartsAt().format(WHEN);
        List<Mail> mails = new ArrayList<>();

        java.util.Map<String, String> cancelValues = candidateValues(i, null);
        cancelValues.put("message", candidateMessage == null ? "" : candidateMessage);
        EmailTemplateService.Rendered cancelled = templates.render(EmailTemplateType.ENTRETIEN_ANNULATION,
                i.getApplication(), cancelValues);
        mails.add(new Mail(c.getUser().getEmail(), cancelled.subject(), cancelled.body(),
                ics(i, "Entretien – " + job.getTitle() + " (" + company + ")", null, true)));

        String applicationLink = frontendUrl + "/recruteur/candidatures/" + i.getApplication().getId();
        EmailService.Attachment teamIcs = ics(i, "Entretien – " + candidateName + " – " + job.getTitle(), null, true);
        for (User p : i.getParticipants()) {
            String body = "Bonjour " + p.getFirstName() + ",\n\nL'entretien de " + candidateName + " (" + job.getTitle()
                    + ") prévu le " + when + " est annulé.\nMotif : " + i.getCancelReason()
                    + "\n\nFiche de la candidature : " + applicationLink;
            mails.add(new Mail(p.getEmail(), "Entretien annulé – " + candidateName + " – " + job.getTitle(), body, teamIcs));
        }
        sendAfterCommit(mails);
    }

    /** Rappel 24 h ou 1 h avant (sans .ics : l'événement est déjà dans l'agenda). */
    public void sendReminder(Interview i, boolean lastHour) {
        Job job = i.getApplication().getJob();
        CandidateProfile c = i.getApplication().getCandidate();
        String company = job.getCompany().getName();
        String candidateName = c.getFirstName() + " " + c.getLastName();
        String delay = lastHour ? "dans moins d'une heure" : "dans moins de 24 heures";
        List<Mail> mails = new ArrayList<>();

        String confirm = i.getStatus() == InterviewStatus.CONFIRME ? "" : """

                Vous n'avez pas encore confirmé votre présence : merci de le faire (ou de proposer un autre créneau)
                dans votre espace : %s/candidat/candidatures/%d
                """.formatted(frontendUrl, i.getApplication().getId());
        String candidateBody = """
                Bonjour %s,

                Pour rappel, votre entretien pour le poste « %s » chez %s a lieu %s.

                %s%s
                Cordialement,
                L'équipe recrutement de %s""".formatted(
                c.getFirstName(), job.getTitle(), company, delay, details(i, true), confirm, company);
        String when = i.getStartsAt().format(WHEN);
        mails.add(new Mail(c.getUser().getEmail(), "Rappel : entretien le " + when + " – " + job.getTitle(),
                candidateBody, null));

        String applicationLink = frontendUrl + "/recruteur/candidatures/" + i.getApplication().getId();
        for (User p : i.getParticipants()) {
            String body = """
                    Bonjour %s,

                    Rappel : l'entretien de %s pour le poste « %s » a lieu %s.

                    %s
                    Fiche de la candidature : %s""".formatted(
                    p.getFirstName(), candidateName, job.getTitle(), delay, details(i, false), applicationLink);
            mails.add(new Mail(p.getEmail(), "Rappel : entretien avec " + candidateName + " le " + when, body, null));
        }
        sendAfterCommit(mails);
    }

    // =================== Contenu ===================

    /** Valeurs propres aux entretiens pour les modèles du candidat ({@code before} : ancien créneau, report). */
    private java.util.Map<String, String> candidateValues(Interview i, String before) {
        java.util.Map<String, String> values = new java.util.HashMap<>();
        values.put("date_entretien", i.getStartsAt().format(WHEN));
        values.put("details", details(i, true));
        values.put("lien", frontendUrl + "/candidat/candidatures/" + i.getApplication().getId());
        if (before != null) values.put("ancienne_date", before);
        return values;
    }

    private String details(Interview i, boolean forCandidate) {
        StringBuilder sb = new StringBuilder();
        sb.append("Date : ").append(i.getStartsAt().format(WHEN))
                .append(" (durée : ").append(duration(i.getDurationMinutes())).append(")\n");
        sb.append("Type : ").append(typeLabel(i.getInterviewType())).append('\n');
        if (i.getMeetingUrl() != null) sb.append("Lien de la visioconférence : ").append(i.getMeetingUrl()).append('\n');
        if (i.getLocation() != null) {
            sb.append(i.getInterviewType() == InterviewType.TELEPHONE ? "Téléphone : " : "Lieu : ")
                    .append(i.getLocation()).append('\n');
        }
        if (forCandidate && i.getCandidateMessage() != null) {
            sb.append("\nConsignes :\n").append(i.getCandidateMessage()).append('\n');
        }
        return sb.toString();
    }

    private static String candidateDescription(Interview i) {
        StringBuilder sb = new StringBuilder();
        if (i.getMeetingUrl() != null) sb.append("Lien : ").append(i.getMeetingUrl()).append('\n');
        if (i.getCandidateMessage() != null) sb.append(i.getCandidateMessage());
        return sb.isEmpty() ? null : sb.toString().trim();
    }

    private EmailService.Attachment ics(Interview i, String summary, String description) {
        return ics(i, summary, description, false);
    }

    private EmailService.Attachment ics(Interview i, String summary, String description, boolean cancelled) {
        IcsCalendar.Event event = new IcsCalendar.Event(
                "interview-" + i.getId() + "@plateforme-recrutement", i.getIcsSequence(),
                i.getStartsAt(), i.getEndsAt(), clock.zone(), summary, description,
                i.getInterviewType() == InterviewType.VISIO ? i.getMeetingUrl() : i.getLocation(),
                i.getMeetingUrl(), cancelled);
        return new EmailService.Attachment("entretien.ics", IcsCalendar.CONTENT_TYPE,
                IcsCalendar.build(event, Instant.now()));
    }

    private static String typeLabel(InterviewType t) {
        return switch (t) {
            case TELEPHONE -> "téléphone";
            case VISIO -> "visioconférence";
            case PRESENTIEL -> "en présentiel";
        };
    }

    private static String duration(int minutes) {
        if (minutes < 60) return minutes + " min";
        int h = minutes / 60;
        int m = minutes % 60;
        return m == 0 ? h + " h" : h + " h " + m;
    }

    private void sendAfterCommit(List<Mail> mails) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                mails.forEach(m -> {
                    if (m.ics() == null) emailService.send(m.to(), m.subject(), m.body());
                    else emailService.send(m.to(), m.subject(), m.body(), m.ics());
                });
            }
        });
    }
}
