package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.NotificationPreference;
import platform.enums.NotificationType;

import java.util.Collection;
import java.util.List;

public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreference, Long> {
    List<NotificationPreference> findByUserId(Long userId);
    List<NotificationPreference> findByUserIdInAndNotificationType(Collection<Long> userIds, NotificationType type);
}
