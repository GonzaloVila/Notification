package com.platform.notification.application.notification.dto;

import com.platform.notification.domain.notification.NotificationStatus;
import com.platform.notification.domain.notification.NotificationType;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

public final class NotificationDtos {

    private NotificationDtos() {}

    @Data
    @Builder
    public static class NotificationResponse {
        private Long id;
        private NotificationType type;
        private NotificationStatus status;
        private String recipient;
        private String subject;
        private String eventType;
        private String eventId;
        private int retryCount;
        private String errorMessage;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }
}
