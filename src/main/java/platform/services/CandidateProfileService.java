package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.request.UpdateProfileRequest;
import platform.dto.response.ProfileResponse;
import platform.entities.CandidateProfile;
import platform.entities.User;
import platform.enums.ProfileVisibility;
import platform.exception.ResourceNotFoundException;
import platform.repositories.CandidateProfileRepository;

@Service
@RequiredArgsConstructor
public class CandidateProfileService {

    private final CandidateProfileRepository profileRepository;

    @Transactional(readOnly = true)
    public ProfileResponse getMyProfile(Long userId) {
        return toResponse(findProfile(userId));
    }

    @Transactional
    public ProfileResponse updateMyProfile(Long userId, UpdateProfileRequest req) {
        CandidateProfile profile = findProfile(userId);

        profile.setFirstName(req.firstName().trim());
        profile.setLastName(req.lastName().trim());
        profile.setPhone(clean(req.phone()));
        profile.setCity(clean(req.city()));
        profile.setCountry(clean(req.country()));
        profile.setHeadline(clean(req.headline()));
        profile.setSummary(clean(req.summary()));
        profile.setBirthDate(req.birthDate());
        profile.setLinkedinUrl(clean(req.linkedinUrl()));
        profile.setGithubUrl(clean(req.githubUrl()));
        profile.setPortfolioUrl(clean(req.portfolioUrl()));
        profile.setDesiredContractType(req.desiredContractType());
        profile.setDesiredLocation(clean(req.desiredLocation()));
        profile.setMobile(req.mobile());
        profile.setExpectedSalary(req.expectedSalary());

        // garder le nom du compte synchronisé avec celui du profil
        User user = profile.getUser();
        user.setFirstName(profile.getFirstName());
        user.setLastName(profile.getLastName());

        return toResponse(profile);   // les modifications sont enregistrées à la fin de la transaction
    }

    private CandidateProfile findProfile(Long userId) {
        return profileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profil candidat introuvable"));
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static ProfileResponse toResponse(CandidateProfile p) {
        return new ProfileResponse(
                p.getId(), p.getFirstName(), p.getLastName(), p.getUser().getEmail(),
                p.getPhone(), p.getCity(), p.getCountry(), p.getHeadline(), p.getSummary(),
                p.getBirthDate(), p.getLinkedinUrl(), p.getGithubUrl(), p.getPortfolioUrl(),
                p.getDesiredContractType(), p.getDesiredLocation(), p.isMobile(),
                p.getExpectedSalary(), p.getVisibility(), p.getPhotoPath() != null);
    }

    @Transactional
    public ProfileResponse updateVisibility(Long userId, ProfileVisibility visibility) {
        CandidateProfile profile = findProfile(userId);
        profile.setVisibility(visibility);
        return toResponse(profile);
    }
}