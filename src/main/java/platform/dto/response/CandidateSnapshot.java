package platform.dto.response;

import java.util.List;

/** Profil du candidat tel que l'entreprise le voit sur la fiche d'une candidature. */
public record CandidateSnapshot(
        Long id, String firstName, String lastName, String email, String phone,
        String city, String country, String headline, String summary,
        String linkedinUrl, String githubUrl, String portfolioUrl,
        List<ExperienceResponse> experiences,
        List<EducationResponse> educations,
        List<SkillResponse> skills,
        List<LanguageResponse> languages) {}
