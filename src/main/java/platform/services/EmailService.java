package platform.services;

import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import java.nio.charset.StandardCharsets;
import platform.configs.Branding;

/**
 * Envoi des e-mails. En mode développement, ils sont écrits dans la console. Sinon, l'envoi SMTP se fait
 * en arrière-plan (2 envois au plus en parallèle) : la requête qui l'a déclenché (planifier un entretien,
 * déplacer une candidature…) répond tout de suite, même si le serveur de messagerie est lent ou injoignable.
 * Un échec d'envoi est journalisé et ne fait jamais échouer l'action.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {

    /** Pièce jointe d'un e-mail (ex. invitation d'agenda .ics). */
    public record Attachment(String filename, String contentType, byte[] content) {}

    private final JavaMailSender mailSender;

    @Value("${platform.auth.dev-mode:false}")
    private boolean devMode;

    @Value("${spring.mail.username:}")
    private String from;

    private final ExecutorService sender = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "envoi-email");
        t.setDaemon(true);
        return t;
    });

    @jakarta.annotation.PreDestroy
    void stop() {
        sender.shutdown();
    }

    /** Expéditeur affiché « Azo <adresse> » : le destinataire voit le nom de la plateforme, pas une adresse brute. */
    private String sender() {
        return from == null || from.isBlank() ? from : Branding.NAME + " <" + from + ">";
    }

    public void send(String to, String subject, String body) {
        if (devMode) {
            log.info("[DEV] E-mail pour {} | {} | {}", to, subject, body);
            return;
        }
        sender.execute(() -> {
            try {
                SimpleMailMessage msg = new SimpleMailMessage();
                msg.setFrom(sender());
                msg.setTo(to);
                msg.setSubject(subject);
                msg.setText(body);
                mailSender.send(msg);
            } catch (Exception e) {
                // un échec d'envoi ne doit pas faire échouer l'action (inscription, entretien…)
                log.error("Échec d'envoi de l'e-mail à {}", to, e);
            }
        });
    }

    public void send(String to, String subject, String body, Attachment attachment) {
        if (devMode) {
            log.info("[DEV] E-mail pour {} | {} | {}\n[DEV] Pièce jointe {} :\n{}", to, subject, body,
                    attachment.filename(), new String(attachment.content(), StandardCharsets.UTF_8));
            return;
        }
        sender.execute(() -> {
            try {
                MimeMessage msg = mailSender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(msg, true, StandardCharsets.UTF_8.name());
                helper.setFrom(sender());
                helper.setTo(to);
                helper.setSubject(subject);
                helper.setText(body);
                helper.addAttachment(attachment.filename(), new ByteArrayResource(attachment.content()),
                        attachment.contentType());
                mailSender.send(msg);
            } catch (Exception e) {
                log.error("Échec d'envoi de l'e-mail à {}", to, e);
            }
        });
    }
}
