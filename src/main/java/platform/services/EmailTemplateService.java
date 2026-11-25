package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import platform.dto.request.EmailTemplateRequest;
import platform.dto.response.EmailPreview;
import platform.dto.response.EmailTemplateView;
import platform.entities.Application;
import platform.entities.Company;
import platform.entities.EmailTemplate;
import platform.entities.User;
import platform.enums.EmailTemplateType;
import platform.exception.BusinessException;
import platform.exception.ForbiddenActionException;
import platform.repositories.CompanyRepository;
import platform.repositories.EmailTemplateRepository;
import platform.repositories.UserRepository;
import platform.security.Actor;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Modèles d'e-mails personnalisables par entreprise (8.3).
 * <ul>
 *   <li>Sans personnalisation, le texte par défaut s'applique ; « rétablir » supprime la personnalisation.</li>
 *   <li>À l'enregistrement : toute variable inconnue est refusée, les variables obligatoires doivent figurer
 *       dans le texte (ex. le lien d'un test).</li>
 *   <li>L'administrateur de l'entreprise modifie ; les recruteurs consultent ; les managers n'y ont pas accès.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class EmailTemplateService {

    /** {nom} : lettres (accents compris), chiffres et « _ ». */
    private static final Pattern VARIABLE = Pattern.compile("\\{([\\p{L}0-9_]{1,40})}");
    private static final Map<String, String> ALIASES = Map.of("prénom", "prenom");

    private final EmailTemplateRepository repository;
    private final CompanyRepository companyRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;

    /** Objet et texte prêts à envoyer. */
    public record Rendered(String subject, String body) {}

    // =================== Utilisé par les services qui envoient des e-mails ===================

    /** Rend le modèle de l'entreprise (ou celui par défaut) ; les variables communes viennent de la candidature. */
    // appelée dans la transaction de l'envoi (aucune transaction propre)
    public Rendered render(EmailTemplateType type, Application a, Map<String, String> specific) {
        Map<String, String> values = new HashMap<>(common(a));
        values.putAll(specific);
        Template t = templateOf(a.getJob().getCompany().getId(), type);
        return new Rendered(fill(t.subject(), values).replaceAll("\\s+", " ").strip(), tidy(fill(t.body(), values)));
    }

    /** Rend le modèle et l'envoie au candidat, seulement si la transaction en cours est validée. */
    public void sendAfterCommit(EmailTemplateType type, Application a, Map<String, String> specific) {
        Rendered r = render(type, a, specific);
        String to = a.getCandidate().getUser().getEmail();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                emailService.send(to, r.subject(), r.body());
            }
        });
    }

    /** Modèle brut de l'entreprise (ou celui par défaut), variables non remplacées. */
    // appelée dans la transaction de l'envoi (aucune transaction propre)
    public Template raw(EmailTemplateType type, Long companyId) {
        return templateOf(companyId, type);
    }

    public record Template(String subject, String body) {}

    /** Remplace les variables connues ; une variable sans valeur devient vide. */
    public static String fill(String text, Map<String, String> values) {
        Matcher m = VARIABLE.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String name = ALIASES.getOrDefault(m.group(1), m.group(1));
            String value = values.containsKey(name) ? values.get(name) : m.group();
            m.appendReplacement(sb, Matcher.quoteReplacement(value == null ? "" : value));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** Variables du texte absentes de {@code allowed}, écrites avec leurs accolades (ex. « {societe} »). */
    public static Set<String> unknownVariables(String text, Set<String> allowed) {
        Set<String> unknown = new TreeSet<>();
        Matcher m = VARIABLE.matcher(text);
        while (m.find()) {
            if (!allowed.contains(ALIASES.getOrDefault(m.group(1), m.group(1)))) unknown.add(m.group());
        }
        return unknown;
    }

    public static Map<String, String> common(Application a) {
        Map<String, String> values = new HashMap<>();
        values.put("prenom", a.getCandidate().getFirstName());
        values.put("nom", a.getCandidate().getLastName());
        values.put("poste", a.getJob().getTitle());
        values.put("entreprise", a.getJob().getCompany().getName());
        return values;
    }

    // =================== Gestion des modèles (page « Modèles d'e-mails ») ===================

    @Transactional(readOnly = true)
    public List<EmailTemplateView> list(Actor actor) {
        ensureCanRead(actor);
        Map<String, EmailTemplate> custom = repository.findByCompanyId(actor.companyId()).stream()
                .collect(Collectors.toMap(EmailTemplate::getTemplateType, t -> t, (x, y) -> x));
        return Arrays.stream(EmailTemplateType.values())
                .map(type -> toView(type, custom.get(type.name())))
                .toList();
    }

    @Transactional
    public EmailTemplateView save(Actor actor, EmailTemplateType type, EmailTemplateRequest req) {
        ensureCanEdit(actor);
        String subject = req.subject().strip();
        String body = req.body().strip();
        validate(type, subject, body);
        EmailTemplate t = repository.findByCompanyIdAndTemplateType(actor.companyId(), type.name()).orElseGet(() -> {
            EmailTemplate created = new EmailTemplate();
            created.setCompany(companyRepository.getReferenceById(actor.companyId()));
            created.setTemplateType(type.name());
            return created;
        });
        t.setSubject(subject);
        t.setBody(body);
        t.setUpdatedBy(userRepository.getReferenceById(actor.userId()));
        return toView(type, repository.saveAndFlush(t));
    }

    /** Revient au texte par défaut. */
    @Transactional
    public EmailTemplateView reset(Actor actor, EmailTemplateType type) {
        ensureCanEdit(actor);
        repository.findByCompanyIdAndTemplateType(actor.companyId(), type.name()).ifPresent(repository::delete);
        return toView(type, null);
    }

    /** Aperçu avec des valeurs d'exemple, sans enregistrer (mêmes vérifications que l'enregistrement). */
    @Transactional(readOnly = true)
    public EmailPreview preview(Actor actor, EmailTemplateType type, EmailTemplateRequest req) {
        ensureCanRead(actor);
        validate(type, req.subject(), req.body());
        Map<String, String> examples = new HashMap<>();
        type.variables().forEach(v -> examples.put(v.name(), v.example()));
        Company company = companyRepository.findById(actor.companyId()).orElse(null);
        if (company != null) examples.put("entreprise", company.getName());
        return new EmailPreview(fill(req.subject(), examples).replaceAll("\\s+", " ").strip(), tidy(fill(req.body(), examples)));
    }

    // =================== Règles ===================

    private static void validate(EmailTemplateType type, String subject, String body) {
        Set<String> allowed = type.variables().stream().map(EmailTemplateType.Var::name).collect(Collectors.toSet());
        Set<String> unknown = new TreeSet<>();
        Set<String> used = new LinkedHashSet<>();
        for (String text : List.of(subject, body)) {
            Matcher m = VARIABLE.matcher(text);
            while (m.find()) {
                String name = ALIASES.getOrDefault(m.group(1), m.group(1));
                if (allowed.contains(name)) used.add(name);
                else unknown.add("{" + m.group(1) + "}");
            }
        }
        if (!unknown.isEmpty()) {
            throw new BusinessException("Variable(s) inconnue(s) pour ce modèle : " + String.join(", ", unknown));
        }
        Matcher inBody = VARIABLE.matcher(body);
        Set<String> inBodyNames = new LinkedHashSet<>();
        while (inBody.find()) inBodyNames.add(ALIASES.getOrDefault(inBody.group(1), inBody.group(1)));
        List<String> missing = type.required().stream().filter(r -> !inBodyNames.contains(r)).sorted().map(r -> "{" + r + "}").toList();
        if (!missing.isEmpty()) {
            throw new BusinessException("Le texte doit contenir : " + String.join(", ", missing));
        }
    }

    private Template templateOf(Long companyId, EmailTemplateType type) {
        return repository.findByCompanyIdAndTemplateType(companyId, type.name())
                .map(t -> new Template(t.getSubject(), t.getBody()))
                .orElse(new Template(type.defaultSubject(), type.defaultBody()));
    }

    /** Une variable vide (ex. {message}) ne doit pas laisser plusieurs lignes blanches. */
    private static String tidy(String text) {
        return text.replaceAll("[ \\t]+\\n", "\n").replaceAll("\\n{3,}", "\n\n").strip();
    }

    private static EmailTemplateView toView(EmailTemplateType type, EmailTemplate custom) {
        User by = custom == null ? null : custom.getUpdatedBy();
        return new EmailTemplateView(type, type.label(), type.description(),
                type.variables().stream().map(v -> new EmailTemplateView.Variable(v.name(), v.description(), v.example())).toList(),
                type.required().stream().sorted().toList(),
                custom == null ? type.defaultSubject() : custom.getSubject(),
                custom == null ? type.defaultBody() : custom.getBody(),
                custom != null, type.defaultSubject(), type.defaultBody(),
                custom == null ? null : custom.getUpdatedAt(),
                by == null ? null : by.getFirstName() + " " + by.getLastName());
    }

    private static void ensureCanRead(Actor actor) {
        if (actor.isManager()) {
            throw new ForbiddenActionException("Les modèles d'e-mails sont gérés par l'administrateur et les recruteurs");
        }
    }

    private static void ensureCanEdit(Actor actor) {
        if (!"ADMIN_ENTREPRISE".equals(actor.role())) {
            throw new ForbiddenActionException("Seul l'administrateur de l'entreprise peut modifier les modèles d'e-mails");
        }
    }
}
