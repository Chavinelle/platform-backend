package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.response.DocumentResponse;
import platform.entities.CandidateProfile;
import platform.enums.DocumentType;
import platform.enums.SkillLevel;
import platform.exception.BusinessException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.CandidateProfileRepository;
import platform.repositories.EducationRepository;
import platform.repositories.ExperienceRepository;
import platform.repositories.LanguageRepository;
import platform.repositories.SkillRepository;
import platform.storage.FileDownload;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * « Générer mon CV » : un CV PDF mis en page à partir du profil du candidat (identité, profil, compétences,
 * expériences, formations, langues). Il peut être téléchargé, ou ajouté à ses documents pour postuler avec.
 * Les rubriques vides sont omises.
 */
@Service
@RequiredArgsConstructor
public class CandidateCvService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH);

    private final CandidateProfileRepository profileRepository;
    private final ExperienceRepository experienceRepository;
    private final EducationRepository educationRepository;
    private final SkillRepository skillRepository;
    private final LanguageRepository languageRepository;
    private final DocumentService documentService;
    private final AppClock clock;

    @Transactional(readOnly = true)
    public FileDownload download(Long userId) {
        CandidateProfile p = profile(userId);
        return new FileDownload(new ByteArrayResource(render(p)), fileName(p), "application/pdf");
    }

    @Transactional
    public DocumentResponse saveToDocuments(Long userId) {
        CandidateProfile p = profile(userId);
        return documentService.saveGenerated(userId, render(p), fileName(p), DocumentType.CV);
    }

    private byte[] render(CandidateProfile p) {
        if (blank(p.getFirstName()) || blank(p.getLastName())) {
            throw new BusinessException("Renseignez votre prénom et votre nom dans votre profil avant de générer votre CV");
        }
        Long id = p.getId();
        List<String> links = new ArrayList<>();
        for (String l : new String[]{p.getLinkedinUrl(), p.getGithubUrl(), p.getPortfolioUrl()}) {
            if (!blank(l)) links.add(l);
        }
        var experiences = experienceRepository.findByProfileIdOrderByStartDateDesc(id).stream()
                .map(e -> new CandidateSheetPdf.Experience(e.getJobTitle(), e.getCompanyName(), e.getLocation(),
                        e.getStartDate(), e.isCurrentJob() ? null : e.getEndDate(), e.getDescription()))
                .toList();
        var education = educationRepository.findByProfileIdOrderByStartDateDesc(id).stream()
                .map(e -> new CandidateSheetPdf.Education(e.getDegree(), e.getInstitution(), e.getFieldOfStudy(),
                        e.getStartDate(), e.getEndDate(), e.getDescription()))
                .toList();
        var skills = skillRepository.findByProfileIdOrderByNameAsc(id).stream()
                .map(s -> new CandidateSheetPdf.Skill(s.getName(), level(s.getLevel())))
                .toList();
        var languages = languageRepository.findByProfileIdOrderByNameAsc(id).stream()
                .map(l -> l.getName() + (l.getLevel() == null ? ""
                        : " (" + ("NATIF".equals(l.getLevel().name()) ? "langue maternelle" : l.getLevel().name()) + ")"))
                .toList();
        if (blank(p.getSummary()) && experiences.isEmpty() && education.isEmpty() && skills.isEmpty()) {
            throw new BusinessException("Votre profil est encore vide : ajoutez au moins un résumé, une expérience, "
                    + "une formation ou une compétence pour générer votre CV");
        }
        return CandidateSheetPdf.render(new CandidateSheetPdf.Data(
                p.getFirstName(), p.getLastName(), p.getHeadline(), p.getCity(), p.getCountry(),
                p.getUser().getEmail(), p.getPhone(), links, List.of(), p.getSummary(),
                skills, experiences, education, languages,
                "Curriculum vitae",
                "Curriculum vitae · " + p.getFirstName() + " " + p.getLastName() + " · mis à jour le " + clock.today().format(DAY)),
                true);
    }

    private CandidateProfile profile(Long userId) {
        return profileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profil candidat introuvable"));
    }

    private static String fileName(CandidateProfile p) {
        String v = java.text.Normalizer.normalize(p.getFirstName() + "-" + p.getLastName(), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return "CV-" + (v.isEmpty() ? "candidat" : v) + ".pdf";
    }

    private static String level(SkillLevel l) {
        if (l == null) return null;
        return switch (l) {
            case DEBUTANT -> "Débutant";
            case INTERMEDIAIRE -> "Intermédiaire";
            case AVANCE -> "Avancé";
            case EXPERT -> "Expert";
        };
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
