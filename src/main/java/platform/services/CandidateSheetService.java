package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.response.CandidateSnapshot;
import platform.dto.response.RecruiterAnswerView;
import platform.dto.response.RecruiterApplicationDetail;
import platform.enums.ApplicationSource;
import platform.enums.ApplicationStatus;
import platform.enums.SkillLevel;
import platform.repositories.CompanyRepository;
import platform.security.Actor;
import platform.storage.FileDownload;
import platform.configs.AppClock;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * « Fiche candidat » en PDF : la candidature (poste, étape, message, réponses) et le profil complet du candidat,
 * tels que l'entreprise les voit sur la fiche. Utile notamment quand aucun CV n'est joint.
 * Mêmes droits que la consultation de la candidature ; les notes internes et évaluations n'y figurent pas.
 */
@Service
@RequiredArgsConstructor
public class CandidateSheetService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH);

    private final RecruiterApplicationService applications;
    private final CompanyRepository companyRepository;
    private final AppClock clock;

    @Transactional(readOnly = true)
    public FileDownload sheet(Actor actor, Long applicationId) {
        RecruiterApplicationDetail a = applications.get(actor, applicationId);
        CandidateSnapshot c = a.candidate();
        String company = companyRepository.findById(actor.companyId()).map(x -> x.getName()).orElse("");

        List<String> facts = new ArrayList<>();
        facts.add("Poste : " + a.jobTitle());
        facts.add("Reçue le " + a.appliedAt().format(DAY) + (a.source() == ApplicationSource.PLATEFORME ? "" : " · source : " + source(a.source())));
        facts.add("Statut : " + status(a.status()) + (a.stageName() == null ? "" : " · étape : " + a.stageName())
                + (a.documents().isEmpty() ? " · aucun document joint" : ""));
        List<CandidateSheetPdf.Block> intro = new ArrayList<>();
        intro.add(new CandidateSheetPdf.Block("Candidature", facts));
        if (a.coverLetter() != null) intro.add(new CandidateSheetPdf.Block("Message du candidat", List.of(a.coverLetter())));
        if (!a.answers().isEmpty()) {
            List<String> answers = new ArrayList<>();
            for (RecruiterAnswerView x : a.answers()) {
                answers.add(x.question() + (x.knockoutFailed() ? " (critère éliminatoire non rempli)" : "") + "\n» "
                        + (x.answers().isEmpty() ? "Sans réponse" : String.join(", ", x.answers())));
            }
            intro.add(new CandidateSheetPdf.Block("Réponses aux questions de présélection", answers));
        }

        List<String> links = new ArrayList<>();
        if (c.linkedinUrl() != null) links.add(c.linkedinUrl());
        if (c.githubUrl() != null) links.add(c.githubUrl());
        if (c.portfolioUrl() != null) links.add(c.portfolioUrl());

        byte[] pdf = CandidateSheetPdf.render(new CandidateSheetPdf.Data(
                c.firstName(), c.lastName(), c.headline(), c.city(), c.country(), c.email(), c.phone(), links, intro, c.summary(),
                c.skills().stream().map(s -> new CandidateSheetPdf.Skill(s.name(), skill(s.level()))).toList(),
                c.experiences().stream().map(e -> new CandidateSheetPdf.Experience(e.jobTitle(), e.companyName(), e.location(),
                        e.startDate(), e.currentJob() ? null : e.endDate(), e.description())).toList(),
                c.educations().stream().map(e -> new CandidateSheetPdf.Education(e.degree(), e.institution(), e.fieldOfStudy(),
                        e.startDate(), e.endDate(), e.description())).toList(),
                c.languages().stream().map(l -> l.name() + " (" + ("NATIF".equals(l.level().name()) ? "langue maternelle" : l.level().name()) + ")").toList(),
                "Fiche candidat",
                "Fiche candidat · " + company + " · générée le " + clock.today().format(DAY) + " · document confidentiel"));

        String file = "fiche-" + slug(c.firstName() + "-" + c.lastName()) + ".pdf";
        return new FileDownload(new ByteArrayResource(pdf), file, "application/pdf");
    }

    private static String slug(String s) {
        String v = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return v.isEmpty() ? "candidat" : v;
    }

    private static String skill(SkillLevel l) {
        if (l == null) return null;
        return switch (l) {
            case DEBUTANT -> "Débutant";
            case INTERMEDIAIRE -> "Intermédiaire";
            case AVANCE -> "Avancé";
            case EXPERT -> "Expert";
        };
    }

    private static String status(ApplicationStatus s) {
        return switch (s) {
            case RECUE -> "reçue";
            case EN_COURS -> "en cours d'examen";
            case EMBAUCHEE -> "embauchée";
            case REJETEE -> "non retenue";
            case RETIREE -> "retirée par le candidat";
        };
    }

    private static String source(ApplicationSource s) {
        return switch (s) {
            case PLATEFORME -> "plateforme";
            case COOPTATION -> "cooptation";
            case MANUEL -> "ajout manuel";
            case RESEAUX_SOCIAUX -> "réseaux sociaux";
            case AUTRE -> "autre";
            case VIVIER -> "vivier de talents";
        };
    }
}
