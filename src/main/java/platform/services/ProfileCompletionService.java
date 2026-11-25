package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.response.CompletionItem;
import platform.dto.response.ProfileCompletionResponse;
import platform.entities.CandidateProfile;
import platform.enums.DocumentType;
import platform.exception.ResourceNotFoundException;
import platform.repositories.*;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ProfileCompletionService {

    private static final int MIN_SKILLS = 3;

    private final CandidateProfileRepository profileRepository;
    private final ExperienceRepository experienceRepository;
    private final EducationRepository educationRepository;
    private final SkillRepository skillRepository;
    private final LanguageRepository languageRepository;
    private final DocumentRepository documentRepository;

    @Transactional(readOnly = true)
    public ProfileCompletionResponse compute(Long userId) {
        CandidateProfile p = profileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profil candidat introuvable"));
        Long id = p.getId();

        // les points de tous les critères totalisent 100
        List<CompletionItem> items = List.of(
                item("phone", "Renseigner votre téléphone", 5, filled(p.getPhone())),
                item("location", "Indiquer votre ville et votre pays", 5,
                        filled(p.getCity()) && filled(p.getCountry())),
                item("headline", "Ajouter un titre professionnel", 10, filled(p.getHeadline())),
                item("summary", "Rédiger un résumé", 10, filled(p.getSummary())),
                item("photo", "Ajouter une photo", 10, p.getPhotoPath() != null),
                item("links", "Ajouter un lien (LinkedIn, GitHub ou portfolio)", 5,
                        filled(p.getLinkedinUrl()) || filled(p.getGithubUrl()) || filled(p.getPortfolioUrl())),
                item("experience", "Ajouter une expérience", 15, experienceRepository.countByProfileId(id) > 0),
                item("education", "Ajouter une formation", 10, educationRepository.countByProfileId(id) > 0),
                item("skills", "Ajouter au moins " + MIN_SKILLS + " compétences", 10,
                        skillRepository.countByProfileId(id) >= MIN_SKILLS),
                item("languages", "Ajouter une langue", 5, languageRepository.countByProfileId(id) > 0),
                item("cv", "Envoyer un CV", 15,
                        documentRepository.existsByProfileIdAndDocType(id, DocumentType.CV))
        );

        int percentage = items.stream().filter(CompletionItem::done).mapToInt(CompletionItem::points).sum();
        return new ProfileCompletionResponse(percentage, items);
    }

    private static CompletionItem item(String key, String label, int points, boolean done) {
        return new CompletionItem(key, label, points, done);
    }

    private static boolean filled(String value) {
        return value != null && !value.isBlank();
    }
}