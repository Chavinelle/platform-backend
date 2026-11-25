package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.response.SavedJobItem;
import platform.entities.*;
import platform.exception.BusinessException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.ApplicationRepository;
import platform.repositories.CandidateProfileRepository;
import platform.repositories.SavedJobRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class SavedJobService {

    private static final int MAX_SAVED = 100;

    private final SavedJobRepository savedJobRepository;
    private final ApplicationRepository applicationRepository;
    private final CandidateProfileRepository profileRepository;
    private final PublicJobService publicJobService;
    private final AppClock clock;

    @Transactional(readOnly = true)
    public List<SavedJobItem> list(Long userId) {
        CandidateProfile profile = profile(userId);
        List<SavedJob> saved = savedJobRepository.findByCandidateIdOrderBySavedAtDesc(profile.getId());

        Set<Long> applied = saved.isEmpty() ? Set.of() : new HashSet<>(applicationRepository.findAppliedJobIds(
                profile.getId(), saved.stream().map(s -> s.getJob().getId()).toList()));

        LocalDateTime now = clock.now();
        LocalDate today = clock.today();
        return saved.stream().map(s -> {
            Job job = s.getJob();
            Company company = job.getCompany();
            return new SavedJobItem(job.getId(), job.getTitle(),
                    company.getId(), company.getName(), company.getLogoPath() != null,
                    job.getCity(), job.getCountry(), job.getContractType(), job.getDeadline(), s.getSavedAt(),
                    PublicJobVisibility.isVisible(job, now, today), applied.contains(job.getId()));
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<Long> savedIds(Long userId) {
        return savedJobRepository.findByCandidateIdOrderBySavedAtDesc(profile(userId).getId()).stream()
                .map(s -> s.getJob().getId()).toList();
    }

    @Transactional(readOnly = true)
    public List<Long> appliedIds(Long userId) {
        return applicationRepository.findJobIdsByCandidateId(profile(userId).getId());
    }

    /** Idempotent : ajouter un favori déjà présent ne fait rien. */
    @Transactional
    public void save(Long userId, Long jobId) {
        CandidateProfile profile = profile(userId);
        if (savedJobRepository.existsByCandidateIdAndJobId(profile.getId(), jobId)) return;

        Job job = publicJobService.findVisible(jobId);                  // 404 si l'offre n'est pas visible
        if (savedJobRepository.countByCandidateId(profile.getId()) >= MAX_SAVED) {
            throw new BusinessException("Vous ne pouvez pas enregistrer plus de " + MAX_SAVED + " offres");
        }
        SavedJob saved = new SavedJob();
        saved.setCandidate(profile);
        saved.setJob(job);
        savedJobRepository.save(saved);
    }

    /** Idempotent : retirer un favori absent ne fait rien. */
    @Transactional
    public void remove(Long userId, Long jobId) {
        savedJobRepository.findByCandidateIdAndJobId(profile(userId).getId(), jobId)
                .ifPresent(savedJobRepository::delete);
    }

    private CandidateProfile profile(Long userId) {
        return profileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profil candidat introuvable"));
    }
}