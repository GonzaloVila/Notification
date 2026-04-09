package com.platform.notification.application.notification.service;

import com.platform.notification.application.notification.dto.NotificationDtos;
import com.platform.notification.application.notification.mapper.NotificationMapper;
import com.platform.notification.domain.notification.Notification;
import com.platform.notification.domain.notification.NotificationRepository;
import com.platform.notification.domain.notification.NotificationStatus;
import com.platform.notification.domain.notification.NotificationType;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationQueryService {

    private final NotificationRepository notificationRepository;
    private final NotificationMapper notificationMapper;

    @Transactional(readOnly = true)
    public Page<NotificationDtos.NotificationResponse> findAll(Pageable pageable) {
        return notificationRepository.findAll(pageable).map(notificationMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<NotificationDtos.NotificationResponse> findByStatus(NotificationStatus status, Pageable pageable) {
        return notificationRepository.findByStatus(status, pageable).map(notificationMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<NotificationDtos.NotificationResponse> findByType(NotificationType type, Pageable pageable) {
        return notificationRepository.findByType(type, pageable).map(notificationMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public NotificationDtos.NotificationResponse findById(Long id) {
        return notificationRepository.findById(id)
                .map(notificationMapper::toResponse)
                .orElseThrow(() -> new RuntimeException("Notification not found: " + id));
    }
}
