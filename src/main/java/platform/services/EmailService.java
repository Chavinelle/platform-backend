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

import java.nio.charset.StandardCharsets;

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

    public void send(String to, String subject, String body) {
        if (devMode) {
            log.info("[DEV] E-mail pour {} | {} | {}", to, subject, body);
            return;
        }
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(from);
            msg.setTo(to);
            msg.setSubject(subject);
            msg.setText(body);
            mailSender.send(msg);
        } catch (Exception e) {
            // un échec d'envoi ne doit pas faire échouer l'inscription
            log.error("Échec d'envoi de l'e-mail à {}", to, e);
        }
    }

    public void send(String to, String subject, String body, Attachment attachment) {
        if (devMode) {
            log.info("[DEV] E-mail pour {} | {} | {}\n[DEV] Pièce jointe {} :\n{}", to, subject, body,
                    attachment.filename(), new String(attachment.content(), StandardCharsets.UTF_8));
            return;
        }
        try {
            MimeMessage msg = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(msg, true, StandardCharsets.UTF_8.name());
            helper.setFrom(from);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(body);
            helper.addAttachment(attachment.filename(), new ByteArrayResource(attachment.content()),
                    attachment.contentType());
            mailSender.send(msg);
        } catch (Exception e) {
            log.error("Échec d'envoi de l'e-mail à {}", to, e);
        }
    }
}
