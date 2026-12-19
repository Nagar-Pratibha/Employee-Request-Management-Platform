package com.example.employeeplatform.notification.service;

import com.example.employeeplatform.common.Exceptions.NotFoundException;
import com.example.employeeplatform.common.PageResponse;
import com.example.employeeplatform.notification.dto.NotificationDto;
import com.example.employeeplatform.notification.repository.NotificationRepository;
import java.util.Map;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** In-app notification inbox of the authenticated user. */
@Service
public class NotificationService {

    private final NotificationRepository repository;

    public NotificationService(NotificationRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationDto> list(Long userId, boolean unreadOnly, int page, int size) {
        Pageable pageable = PageResponse.pageable(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        var result = unreadOnly
                ? repository.findByUserIdAndReadFalse(userId, pageable)
                : repository.findByUserId(userId, pageable);
        return PageResponse.of(result, NotificationDto::of);
    }

    @Transactional(readOnly = true)
    public Map<String, Long> unreadCount(Long userId) {
        return Map.of("unread", repository.countByUserIdAndReadFalse(userId));
    }

    /** A user can only mark their own notifications; others look like "not found". */
    @Transactional
    public void markRead(Long userId, Long notificationId) {
        if (repository.markRead(notificationId, userId) == 0) {
            throw new NotFoundException("Notification not found.");
        }
    }

    @Transactional
    public Map<String, Integer> markAllRead(Long userId) {
        return Map.of("updated", repository.markAllRead(userId));
    }
}
