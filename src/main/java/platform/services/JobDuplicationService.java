package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.response.JobDetailResponse;
import platform.entities.*;
import platform.enums.UserStatus;
import platform.exception.ResourceNotFoundException;
import platform.repositories.JobQuestionRepository;
import platform.repositories.JobRepository;
import platform.repositories.PipelineStageRepository;
import platform.repositories.UserRepository;
import platform.security.Actor;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class JobDuplicationService {

    private static final String PREFIX = "Copie de ";
    private static final int MAX_TITLE = 150;

    private final JobRepository jobRepository;
    private final JobQuestionRepository questionRepository;
    private final PipelineStageRepository stageRepository;
    private final UserRepository userRepository;
    private final PipelineService pipelineService;
    private final JobService jobService;

    @Transactional
    public JobDetailResponse duplicate(Actor actor, Long sourceId) {
        Job source = jobRepository.findByIdAndCompanyId(sourceId, actor.companyId())
                .orElseThrow(() -> new ResourceNotFoundException("Offre introuvable"));
        if (source.getModeratedAt() != null) {
            // sinon la copie permettrait de republier une offre retirée par la modération
            throw new platform.exception.BusinessException("Une offre retirée par la modération ne peut pas être dupliquée");
        }

        Job copy = new Job();
        copy.setCompany(source.getCompany());
        copy.setCreatedBy(userRepository.getReferenceById(actor.userId()));
        copy.setDepartment(source.getDepartment());
        copy.setManager(activeOrNull(source.getManager()));
        copy.setTitle(copyTitle(source.getTitle()));
        copy.setDescription(source.getDescription());
        copy.setMissions(source.getMissions());
        copy.setRequiredProfile(source.getRequiredProfile());
        copy.setBenefits(source.getBenefits());
        copy.setContractType(source.getContractType());
        copy.setExperienceLevel(source.getExperienceLevel());
        copy.setCity(source.getCity());
        copy.setCountry(source.getCountry());
        copy.setRemotePolicy(source.getRemotePolicy());
        copy.setSalaryMin(source.getSalaryMin());
        copy.setSalaryMax(source.getSalaryMax());
        copy.setSalaryCurrency(source.getSalaryCurrency());
        copy.setPositionsCount(source.getPositionsCount());
        copy.getSkills().addAll(source.getSkills());
        source.getEvaluators().stream()
                .filter(u -> u.getStatus() == UserStatus.ACTIF)
                .forEach(copy.getEvaluators()::add);
        // statut BROUILLON, date limite, publication, clôture et vues : valeurs par défaut (vides)
        jobRepository.save(copy);

        copyQuestions(source, copy);
        copyPipeline(source, copy);

        return jobService.get(actor, copy.getId());
    }

    private void copyQuestions(Job source, Job copy) {
        for (JobQuestion q : questionRepository.findByJobIdOrderBySortOrderAsc(source.getId())) {
            JobQuestion c = new JobQuestion();
            c.setJob(copy);
            c.setSortOrder(q.getSortOrder());
            c.setLabel(q.getLabel());
            c.setQuestionType(q.getQuestionType());
            c.setRequired(q.isRequired());
            c.setKnockout(q.isKnockout());
            c.setExpectedAnswer(q.getExpectedAnswer());
            for (JobQuestionOption o : q.getOptions()) {
                JobQuestionOption oc = new JobQuestionOption();
                oc.setQuestion(c);
                oc.setSortOrder(o.getSortOrder());
                oc.setLabel(o.getLabel());
                oc.setAccepted(o.isAccepted());
                c.getOptions().add(oc);
            }
            questionRepository.save(c);
        }
    }

    private void copyPipeline(Job source, Job copy) {
        List<PipelineStage> stages = stageRepository.findByJobIdOrderBySortOrderAsc(source.getId());
        if (stages.isEmpty()) {
            pipelineService.createForJob(copy);     // l'original n'avait pas encore de pipeline : modèle de l'entreprise
            return;
        }
        List<PipelineStage> copies = new ArrayList<>();
        for (PipelineStage s : stages) {
            PipelineStage c = new PipelineStage();
            c.setCompany(copy.getCompany());
            c.setJob(copy);
            c.setName(s.getName());
            c.setColor(s.getColor());
            c.setKind(s.getKind());
            c.setSortOrder(s.getSortOrder());
            copies.add(c);
        }
        stageRepository.saveAll(copies);
    }

    private static User activeOrNull(User user) {
        return user != null && user.getStatus() == UserStatus.ACTIF ? user : null;
    }

    private static String copyTitle(String title) {
        String result = PREFIX + title;
        return result.length() > MAX_TITLE ? result.substring(0, MAX_TITLE) : result;
    }
}