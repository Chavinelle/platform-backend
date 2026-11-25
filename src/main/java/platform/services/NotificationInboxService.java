package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.response.NotificationView;
import platform.dto.response.PageResponse;
import platform.entities.Notification;
import platform.exception.ResourceNotFoundException;
import platform.repositories.NotificationRepository;

/** Notifications de l'utilisateur connecté (cloche, 8.4) : chacun ne voit que les siennes. */
@Service
@RequiredArgsConstructor
public class NotificationInboxService {

    static final int MAX_PAGE_SIZE = 50;

    private final NotificationRepository repository;
    private final AppClock clock;

    @Transactional(readOnly = true)
    public PageResponse<NotificationView> list(Long userId, boolean unreadOnly, int page, int size) {
        PageRequest request = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
        Page<Notification> result = unreadOnly
                ? repository.findByUserIdAndReadAtIsNullOrderByCreatedAtDescIdDesc(userId, request)
                : repository.findByUserIdOrderByCreatedAtDescIdDesc(userId, request);
        return new PageResponse<>(result.getContent().stream().map(NotificationInboxService::toView).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return repository.countByUserIdAndReadAtIsNull(userId);
    }

    /** Sans effet si elle est déjà lue. */
    @Transactional
    public NotificationView markRead(Long userId, Long id) {
        Notification n = repository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification introuvable"));
        if (n.getReadAt() == null) n.setReadAt(clock.now());
        return toView(n);
    }

    @Transactional
    public int markAllRead(Long userId) {
        return repository.markAllRead(userId, clock.now());
    }

    private static NotificationView toView(Notification n) {
        return new NotificationView(n.getId(), n.getNotificationType(), n.getTitle(), n.getBody(), n.getLink(),
                n.getReadAt() != null, n.getCreatedAt());
    }
}
