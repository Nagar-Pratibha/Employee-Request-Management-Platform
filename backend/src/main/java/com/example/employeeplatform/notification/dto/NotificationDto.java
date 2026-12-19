package com.example.employeeplatform.notification.dto;

import com.example.employeeplatform.notification.entity.Notification;
import java.time.Instant;

public record NotificationDto(
        Long id,
        Long requestId,
        String message,
        String notificationType,
        boolean read,
        Instant createdAt) {

    public static NotificationDto of(Notification n) {
        return new NotificationDto(n.getId(), n.getRequest() == null ? null : n.getRequest().getId(),
                n.getMessage(), n.getNotificationType().name(), n.isRead(), n.getCreatedAt());
    }
}
