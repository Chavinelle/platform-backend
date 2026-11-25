package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.dto.request.NotificationPreferencesRequest;
import platform.dto.response.NotificationPreferenceView;
import platform.entities.NotificationPreference;
import platform.entities.User;
import platform.enums.NotificationType;
import platform.exception.BusinessException;
import platform.exception.ResourceNotFoundException;
import platform.repositories.NotificationPreferenceRepository;
import platform.repositories.UserRepository;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Préférences de notification de l'utilisateur connecté (8.6) : pour chaque type qui le concerne,
 * notification dans l'application et e-mail. Un e-mail indispensable (TOUJOURS) ne peut pas être désactivé.
 */
@Service
@RequiredArgsConstructor
public class NotificationPreferenceService {

    private final NotificationPreferenceRepository repository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<NotificationPreferenceView> get(Long userId) {
        User user = user(userId);
        boolean candidate = NotificationService.isCandidate(user);
        Map<NotificationType, NotificationPreference> saved = repository.findByUserId(userId).stream()
                .collect(Collectors.toMap(NotificationPreference::getNotificationType, Function.identity(), (x, y) -> x));
        return Arrays.stream(NotificationType.values())
                .filter(t -> t.concerns(candidate))
                .map(t -> toView(t, saved.get(t), candidate))
                .toList();
    }

    @Transactional
    public List<NotificationPreferenceView> update(Long userId, NotificationPreferencesRequest req) {
        User user = user(userId);
        boolean candidate = NotificationService.isCandidate(user);
        Map<NotificationType, NotificationPreference> saved = repository.findByUserId(userId).stream()
                .collect(Collectors.toMap(NotificationPreference::getNotificationType, Function.identity(), (x, y) -> x));
        for (NotificationPreferencesRequest.Item item : req.preferences()) {
            NotificationType type = item.type();
            if (!type.concerns(candidate)) {
                throw new BusinessException("Ce type de notification ne vous concerne pas : " + type.label());
            }
            NotificationPreference p = saved.computeIfAbsent(type, t -> {
                NotificationPreference created = new NotificationPreference();
                created.setUser(user);
                created.setNotificationType(t);
                return created;
            });
            p.setInApp(item.inApp());
            // seul un e-mail facultatif suit le choix de l'utilisateur
            p.setEmail(type.emailMode() == NotificationType.EmailMode.FACULTATIF && item.email());
            repository.save(p);
        }
        repository.flush();
        return get(userId);
    }

    private static NotificationPreferenceView toView(NotificationType t, NotificationPreference p, boolean candidate) {
        boolean email = switch (t.emailMode()) {
            case TOUJOURS -> true;
            case AUCUN -> false;
            case FACULTATIF -> p == null ? t.defaultEmail(candidate) : p.isEmail();
        };
        return new NotificationPreferenceView(t, t.label(), p == null || p.isInApp(), email, t.emailMode());
    }

    private User user(Long userId) {
        return userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable"));
    }
}
