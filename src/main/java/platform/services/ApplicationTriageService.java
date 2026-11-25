package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.response.RecruiterApplicationDetail;
import platform.entities.Application;
import platform.exception.ForbiddenActionException;
import platform.repositories.ApplicationRepository;
import platform.security.Actor;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Tri rapide des candidatures par l'équipe RH : note sur 5 étoiles et étiquettes. */
@Service
@RequiredArgsConstructor
public class ApplicationTriageService {

    private final RecruiterApplicationService applications;
    private final ApplicationRepository applicationRepository;

    @Transactional
    public RecruiterApplicationDetail rate(Actor actor, Long applicationId, Integer rating) {
        Application a = editable(actor, applicationId);
        a.setRating(rating == null ? null : rating.shortValue());
        return applications.get(actor, applicationId);
    }

    @Transactional
    public RecruiterApplicationDetail setTags(Actor actor, Long applicationId, List<String> tags) {
        Application a = editable(actor, applicationId);
        Map<String, String> unique = new LinkedHashMap<>();       // sans doublon, sans tenir compte de la casse
        for (String tag : tags) {
            String t = tag.trim().replaceAll("\\s+", " ");
            if (!t.isEmpty()) unique.putIfAbsent(t.toLowerCase(), t);
        }
        a.getTags().clear();
        a.getTags().addAll(unique.values());
        return applications.get(actor, applicationId);
    }

    /** Étiquettes déjà utilisées dans l'entreprise, proposées à la saisie. */
    @Transactional(readOnly = true)
    public List<String> suggestions(Actor actor) {
        return applicationRepository.findTagsUsedByCompany(actor.companyId());
    }

    private Application editable(Actor actor, Long applicationId) {
        if (!RecruiterApplicationService.canManage(actor)) {
            throw new ForbiddenActionException("Un manager ne peut pas noter ni étiqueter une candidature");
        }
        return applications.findApplication(actor, applicationId);
    }
}
