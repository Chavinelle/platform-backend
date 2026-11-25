package platform.dto.response;

import platform.enums.EmailTemplateType;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Modèle d'e-mail de l'entreprise. {@code customized} : false si le texte par défaut s'applique.
 * {@code defaultSubject}/{@code defaultBody} permettent de comparer ou de revenir au texte d'origine.
 */
public record EmailTemplateView(
        EmailTemplateType type, String label, String description, List<Variable> variables, List<String> required,
        String subject, String body, boolean customized, String defaultSubject, String defaultBody,
        LocalDateTime updatedAt, String updatedByName) {

    public record Variable(String name, String description, String example) {}
}
