package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.request.EducationRequest;
import platform.dto.request.ExperienceRequest;
import platform.dto.request.LanguageRequest;
import platform.dto.request.SkillRequest;
import platform.dto.response.EducationResponse;
import platform.dto.response.ExperienceResponse;
import platform.dto.response.LanguageResponse;
import platform.dto.response.SkillResponse;
import platform.entities.*;
import platform.exception.BusinessException;
import platform.exception.ConflictException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.*;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ProfileSectionService {

    private final CandidateProfileRepository profileRepository;
    private final ExperienceRepository experienceRepository;
    private final EducationRepository educationRepository;
    private final SkillRepository skillRepository;
    private final LanguageRepository languageRepository;

    // =================== Expériences ===================

    @Transactional(readOnly = true)
    public List<ExperienceResponse> listExperiences(Long userId) {
        return experienceRepository.findByProfileIdOrderByStartDateDesc(profile(userId).getId())
                .stream().map(ProfileSectionService::toResponse).toList();
    }

    @Transactional
    public ExperienceResponse createExperience(Long userId, ExperienceRequest req) {
        Experience e = new Experience();
        e.setProfile(profile(userId));
        applyExperience(e, req);
        return toResponse(experienceRepository.save(e));
    }

    @Transactional
    public ExperienceResponse updateExperience(Long userId, Long id, ExperienceRequest req) {
        Experience e = experienceRepository.findByIdAndProfileId(id, profile(userId).getId())
                .orElseThrow(() -> notFound("Expérience"));
        applyExperience(e, req);
        return toResponse(e);
    }

    @Transactional
    public void deleteExperience(Long userId, Long id) {
        Experience e = experienceRepository.findByIdAndProfileId(id, profile(userId).getId())
                .orElseThrow(() -> notFound("Expérience"));
        experienceRepository.delete(e);
    }

    private void applyExperience(Experience e, ExperienceRequest req) {
        LocalDate end = req.currentJob() ? null : req.endDate();
        if (!req.currentJob() && end == null) {
            throw new BusinessException("La date de fin est obligatoire si ce n'est pas votre poste actuel");
        }
        if (end != null && end.isBefore(req.startDate())) {
            throw new BusinessException("La date de fin doit être postérieure à la date de début");
        }
        e.setJobTitle(req.jobTitle().trim());
        e.setCompanyName(req.companyName().trim());
        e.setLocation(clean(req.location()));
        e.setStartDate(req.startDate());
        e.setEndDate(end);
        e.setCurrentJob(req.currentJob());
        e.setDescription(clean(req.description()));
    }

    // =================== Formations ===================

    @Transactional(readOnly = true)
    public List<EducationResponse> listEducations(Long userId) {
        return educationRepository.findByProfileIdOrderByStartDateDesc(profile(userId).getId())
                .stream().map(ProfileSectionService::toResponse).toList();
    }

    @Transactional
    public EducationResponse createEducation(Long userId, EducationRequest req) {
        Education e = new Education();
        e.setProfile(profile(userId));
        applyEducation(e, req);
        return toResponse(educationRepository.save(e));
    }

    @Transactional
    public EducationResponse updateEducation(Long userId, Long id, EducationRequest req) {
        Education e = educationRepository.findByIdAndProfileId(id, profile(userId).getId())
                .orElseThrow(() -> notFound("Formation"));
        applyEducation(e, req);
        return toResponse(e);
    }

    @Transactional
    public void deleteEducation(Long userId, Long id) {
        Education e = educationRepository.findByIdAndProfileId(id, profile(userId).getId())
                .orElseThrow(() -> notFound("Formation"));
        educationRepository.delete(e);
    }

    private void applyEducation(Education e, EducationRequest req) {
        if (req.startDate() != null && req.endDate() != null && req.endDate().isBefore(req.startDate())) {
            throw new BusinessException("La date de fin doit être postérieure à la date de début");
        }
        e.setDegree(req.degree().trim());
        e.setInstitution(req.institution().trim());
        e.setFieldOfStudy(clean(req.fieldOfStudy()));
        e.setStartDate(req.startDate());
        e.setEndDate(req.endDate());
        e.setDescription(clean(req.description()));
    }

    // =================== Compétences ===================

    @Transactional(readOnly = true)
    public List<SkillResponse> listSkills(Long userId) {
        return skillRepository.findByProfileIdOrderByNameAsc(profile(userId).getId())
                .stream().map(ProfileSectionService::toResponse).toList();
    }

    @Transactional
    public SkillResponse createSkill(Long userId, SkillRequest req) {
        CandidateProfile profile = profile(userId);
        String name = req.name().trim();
        if (skillRepository.existsByProfileIdAndNameIgnoreCase(profile.getId(), name)) {
            throw new ConflictException("Cette compétence existe déjà");
        }
        Skill s = new Skill();
        s.setProfile(profile);
        s.setName(name);
        s.setLevel(req.level());
        return toResponse(skillRepository.save(s));
    }

    @Transactional
    public SkillResponse updateSkill(Long userId, Long id, SkillRequest req) {
        CandidateProfile profile = profile(userId);
        Skill s = skillRepository.findByIdAndProfileId(id, profile.getId())
                .orElseThrow(() -> notFound("Compétence"));
        String name = req.name().trim();
        if (!s.getName().equalsIgnoreCase(name)
                && skillRepository.existsByProfileIdAndNameIgnoreCase(profile.getId(), name)) {
            throw new ConflictException("Cette compétence existe déjà");
        }
        s.setName(name);
        s.setLevel(req.level());
        return toResponse(s);
    }

    @Transactional
    public void deleteSkill(Long userId, Long id) {
        Skill s = skillRepository.findByIdAndProfileId(id, profile(userId).getId())
                .orElseThrow(() -> notFound("Compétence"));
        skillRepository.delete(s);
    }

    // =================== Langues ===================

    @Transactional(readOnly = true)
    public List<LanguageResponse> listLanguages(Long userId) {
        return languageRepository.findByProfileIdOrderByNameAsc(profile(userId).getId())
                .stream().map(ProfileSectionService::toResponse).toList();
    }

    @Transactional
    public LanguageResponse createLanguage(Long userId, LanguageRequest req) {
        CandidateProfile profile = profile(userId);
        String name = req.name().trim();
        if (languageRepository.existsByProfileIdAndNameIgnoreCase(profile.getId(), name)) {
            throw new ConflictException("Cette langue existe déjà");
        }
        Language l = new Language();
        l.setProfile(profile);
        l.setName(name);
        l.setLevel(req.level());
        return toResponse(languageRepository.save(l));
    }

    @Transactional
    public LanguageResponse updateLanguage(Long userId, Long id, LanguageRequest req) {
        CandidateProfile profile = profile(userId);
        Language l = languageRepository.findByIdAndProfileId(id, profile.getId())
                .orElseThrow(() -> notFound("Langue"));
        String name = req.name().trim();
        if (!l.getName().equalsIgnoreCase(name)
                && languageRepository.existsByProfileIdAndNameIgnoreCase(profile.getId(), name)) {
            throw new ConflictException("Cette langue existe déjà");
        }
        l.setName(name);
        l.setLevel(req.level());
        return toResponse(l);
    }

    @Transactional
    public void deleteLanguage(Long userId, Long id) {
        Language l = languageRepository.findByIdAndProfileId(id, profile(userId).getId())
                .orElseThrow(() -> notFound("Langue"));
        languageRepository.delete(l);
    }

    // =================== Outils ===================

    private CandidateProfile profile(Long userId) {
        return profileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profil candidat introuvable"));
    }

    private static ResourceNotFoundException notFound(String what) {
        return new ResourceNotFoundException(what + " introuvable");
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static ExperienceResponse toResponse(Experience e) {
        return new ExperienceResponse(e.getId(), e.getJobTitle(), e.getCompanyName(), e.getLocation(),
                e.getStartDate(), e.getEndDate(), e.isCurrentJob(), e.getDescription());
    }

    private static EducationResponse toResponse(Education e) {
        return new EducationResponse(e.getId(), e.getDegree(), e.getInstitution(), e.getFieldOfStudy(),
                e.getStartDate(), e.getEndDate(), e.getDescription());
    }

    private static SkillResponse toResponse(Skill s) {
        return new SkillResponse(s.getId(), s.getName(), s.getLevel());
    }

    private static LanguageResponse toResponse(Language l) {
        return new LanguageResponse(l.getId(), l.getName(), l.getLevel());
    }
}