package platform.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import platform.dto.request.EmailTemplateRequest;
import platform.entities.Application;
import platform.entities.CandidateProfile;
import platform.entities.Company;
import platform.entities.Job;
import platform.enums.EmailTemplateType;
import platform.exception.BusinessException;
import platform.exception.ForbiddenActionException;
import platform.repositories.CompanyRepository;
import platform.repositories.EmailTemplateRepository;
import platform.repositories.UserRepository;
import platform.security.Actor;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;

/** Modèles d'e-mails (8.3) : remplacement des variables et vérifications à l'enregistrement. */
@ExtendWith(MockitoExtension.class)
class EmailTemplateServiceTest {

    @Mock EmailTemplateRepository repository;
    @Mock CompanyRepository companyRepository;
    @Mock UserRepository userRepository;
    @Mock EmailService emailService;

    private EmailTemplateService service;
    private final Actor admin = new Actor(1L, 7L, "ADMIN_ENTREPRISE");

    @BeforeEach
    void setUp() {
        service = new EmailTemplateService(repository, companyRepository, userRepository, emailService);
        lenient().when(repository.findByCompanyIdAndTemplateType(anyLong(), any())).thenReturn(Optional.empty());
        lenient().when(companyRepository.findById(anyLong())).thenReturn(Optional.empty());
    }

    // ---- remplacement ----

    @Test
    @DisplayName("Les variables connues sont remplacées, {prénom} est un synonyme de {prenom}")
    void fillWithAlias() {
        String out = EmailTemplateService.fill("Bonjour {prenom} / {prénom}, poste {poste}",
                Map.of("prenom", "Awa", "poste", "Comptable"));
        assertThat(out).isEqualTo("Bonjour Awa / Awa, poste Comptable");
    }

    @Test
    @DisplayName("Une valeur contenant $ ou \\ est insérée telle quelle")
    void fillSpecialCharacters() {
        assertThat(EmailTemplateService.fill("Salaire : {montant}", Map.of("montant", "1 000 $ \\ net")))
                .isEqualTo("Salaire : 1 000 $ \\ net");
    }

    @Test
    @DisplayName("Variable sans valeur fournie : laissée telle quelle ; valeur nulle : vide")
    void fillMissingAndNull() {
        Map<String, String> values = new HashMap<>();
        values.put("message", null);
        assertThat(EmailTemplateService.fill("{inconnue}|{message}|", values)).isEqualTo("{inconnue}||");
    }

    @Test
    @DisplayName("Variables inconnues listées avec leurs accolades")
    void unknownVariables() {
        assertThat(EmailTemplateService.unknownVariables("{prénom} {societe} {poste} {x}", Set.of("prenom", "poste")))
                .containsExactly("{societe}", "{x}");
    }

    @Test
    @DisplayName("Rendu du modèle par défaut : variables de la candidature, pas de lignes blanches en trop")
    void renderDefault() {
        Company company = new Company();
        company.setId(7L);
        company.setName("Exemple SA");
        Job job = new Job();
        job.setTitle("Développeur Java");
        job.setCompany(company);
        CandidateProfile candidate = new CandidateProfile();
        candidate.setFirstName("Awa");
        candidate.setLastName("Kouassi");
        Application a = new Application();
        a.setJob(job);
        a.setCandidate(candidate);

        EmailTemplateService.Rendered r = service.render(EmailTemplateType.ENTRETIEN_ANNULATION, a,
                Map.of("date_entretien", "lundi 2 mars à 10:00", "message", ""));

        assertThat(r.subject()).isEqualTo("Entretien annulé – Développeur Java – Exemple SA");
        assertThat(r.body()).startsWith("Bonjour Awa,")
                .contains("lundi 2 mars à 10:00")
                .doesNotContain("{")
                .doesNotContain("\n\n\n");
    }

    // ---- vérifications (aperçu = mêmes règles que l'enregistrement) ----

    @Test
    @DisplayName("Variable inconnue pour ce modèle → refus")
    void rejectsUnknownVariable() {
        assertThatThrownBy(() -> service.preview(admin, EmailTemplateType.REJET,
                new EmailTemplateRequest("Objet {poste}", "Bonjour {prenom}, voir {lien}")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("{lien}");
    }

    @Test
    @DisplayName("Variable obligatoire absente du texte (lien du test) → refus")
    void rejectsMissingRequired() {
        assertThatThrownBy(() -> service.preview(admin, EmailTemplateType.TEST_ENVOI,
                new EmailTemplateRequest("Test {lien}", "Bonjour {prenom}, bonne chance")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("{lien}");
    }

    @Test
    @DisplayName("Aperçu valide : valeurs d'exemple")
    void previewWithExamples() {
        var p = service.preview(admin, EmailTemplateType.TEST_ENVOI,
                new EmailTemplateRequest("Test {test}", "Bonjour {prénom}, lien : {lien}"));
        assertThat(p.subject()).isEqualTo("Test Test technique Java");
        assertThat(p.body()).startsWith("Bonjour Awa, lien : ").doesNotContain("{");
    }

    @Test
    @DisplayName("Droits : un manager ne consulte pas, un recruteur ne modifie pas")
    void permissions() {
        EmailTemplateRequest req = new EmailTemplateRequest("Objet", "Texte");
        assertThatThrownBy(() -> service.preview(new Actor(2L, 7L, "MANAGER"), EmailTemplateType.REJET, req))
                .isInstanceOf(ForbiddenActionException.class);
        assertThatThrownBy(() -> service.save(new Actor(3L, 7L, "RECRUTEUR"), EmailTemplateType.REJET, req))
                .isInstanceOf(ForbiddenActionException.class);
    }
}
