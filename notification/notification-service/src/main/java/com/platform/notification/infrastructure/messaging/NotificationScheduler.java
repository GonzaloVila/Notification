package com.platform.notification.infrastructure.messaging;

import com.platform.notification.application.notification.service.NotificationProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically retries notifications stuck in PENDING status.
 * Runs every 5 minutes. Adjust cron expression to suit SLA requirements.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationScheduler {

    private final NotificationProcessor processor;

    @Scheduled(fixedDelayString = "${app.notification.retry-delay-ms:300000}")
    public void retryPendingNotifications() {
        log.debug("Running scheduled retry for pending notifications");
        processor.retryPendingNotifications();
    }
}
