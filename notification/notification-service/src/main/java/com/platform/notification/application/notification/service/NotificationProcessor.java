package com.platform.notification.application.notification.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.notification.domain.notification.Notification;
import com.platform.notification.domain.notification.NotificationRepository;
import com.platform.notification.domain.notification.NotificationStatus;
import com.platform.notification.domain.notification.NotificationType;
import com.platform.notification.domain.webhook.WebhookSubscription;
import com.platform.notification.domain.webhook.WebhookSubscriptionRepository;
import com.platform.notification.infrastructure.channel.email.EmailChannel;
import com.platform.notification.infrastructure.channel.email.EmailDeliveryException;
import com.platform.notification.infrastructure.channel.webhook.WebhookChannel;
import com.platform.notification.infrastructure.channel.webhook.WebhookDeliveryException;
import com.platform.notification.infrastructure.messaging.events.InboundEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Central processor that:
 * 1. Creates Notification records from inbound events
 * 2. Dispatches to the correct channel (email / webhook)
 * 3. Updates status on success or failure
 * 4. Enforces the max-retry limit
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationProcessor {

    private final NotificationRepository notificationRepository;
    private final WebhookSubscriptionRepository webhookSubscriptionRepository;
    private final EmailChannel emailChannel;
    private final WebhookChannel webhookChannel;
    private final ObjectMapper objectMapper;

    @Value("${app.notification.max-retries:3}")
    private int maxRetries;

    // ── Event → Notification creation ────────────────────────────────────────

    @Transactional
    public void processEmailEvent(InboundEvent event) {
        if (event.getEmail() == null) {
            log.warn("Skipping email notification — no email in event [{}]", event.getEventType());
            return;
        }

        Notification notification = Notification.builder()
                .type(NotificationType.EMAIL)
                .recipient(event.getEmail())
                .subject(resolveSubject(event))
                .payload(serializeEvent(event))
                .eventType(event.getEventType())
                .eventId(event.getEventId())
                .build();

        notification = notificationRepository.save(notification);
        dispatchEmail(notification);
    }

    @Transactional
    public void processWebhookEvent(InboundEvent event) {
        List<WebhookSubscription> subscriptions =
                webhookSubscriptionRepository.findByActiveTrueAndEventTypesContaining(event.getEventType());

        if (subscriptions.isEmpty()) {
            log.debug("No active webhook subscriptions for event [{}]", event.getEventType());
            return;
        }

        String payload = serializeEvent(event);

        for (WebhookSubscription subscription : subscriptions) {
            Notification notification = Notification.builder()
                    .type(NotificationType.WEBHOOK)
                    .recipient(subscription.getUrl())
                    .payload(payload)
                    .eventType(event.getEventType())
                    .eventId(event.getEventId())
                    .build();

            notification = notificationRepository.save(notification);
            dispatchWebhook(notification, subscription);
        }
    }

    // ── Dispatch ──────────────────────────────────────────────────────────────

    @Transactional
    public void dispatchEmail(Notification notification) {
        try {
            emailChannel.send(notification);
            notification.markSent();
        } catch (EmailDeliveryException | Exception ex) {
            handleFailure(notification, ex);
        } finally {
            notificationRepository.save(notification);
        }
    }

    @Transactional
    public void dispatchWebhook(Notification notification, WebhookSubscription subscription) {
        try {
            webhookChannel.deliver(notification, subscription);
            notification.markSent();
        } catch (WebhookDeliveryException | Exception ex) {
            handleFailure(notification, ex);
        } finally {
            notificationRepository.save(notification);
        }
    }

    // ── Retry logic ───────────────────────────────────────────────────────────

    private void handleFailure(Notification notification, Exception ex) {
        if (notification.canRetry(maxRetries)) {
            notification.incrementRetry();
            log.warn("Notification [{}] failed (attempt {}/{}): {}",
                    notification.getId(), notification.getRetryCount(), maxRetries, ex.getMessage());
        } else {
            notification.markFailed(ex.getMessage());
            log.error("Notification [{}] permanently FAILED after {} attempts: {}",
                    notification.getId(), maxRetries, ex.getMessage());
        }
    }

    /**
     * Scheduled retry: picks up PENDING notifications that still have retries left.
     * Called from NotificationScheduler.
     */
    @Transactional
    public void retryPendingNotifications() {
        List<Notification> pending = notificationRepository
                .findByStatusAndRetryCountLessThan(NotificationStatus.PENDING, maxRetries);

        if (pending.isEmpty()) return;

        log.info("Retrying [{}] pending notifications", pending.size());

        for (Notification notification : pending) {
            try {
                if (notification.getType() == NotificationType.EMAIL) {
                    dispatchEmail(notification);
                } else if (notification.getType() == NotificationType.WEBHOOK) {
                    // For webhook retries we need to find a matching subscription
                    List<WebhookSubscription> subs = webhookSubscriptionRepository
                            .findByActiveTrueAndEventTypesContaining(notification.getEventType());
                    for (WebhookSubscription sub : subs) {
                        if (sub.getUrl().equals(notification.getRecipient())) {
                            dispatchWebhook(notification, sub);
                            break;
                        }
                    }
                }
            } catch (Exception ex) {
                log.error("Retry dispatch failed for notification [{}]: {}", notification.getId(), ex.getMessage());
            }
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private String resolveSubject(InboundEvent event) {
        return switch (event.getEventType() != null ? event.getEventType() : "") {
            case "UserRegisteredEvent" -> "Welcome to Notification Platform!";
            case "PasswordChangedEvent" -> "Security Notice: Your password was changed";
            default -> "Notification from Platform";
        };
    }

    private String serializeEvent(InboundEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            log.warn("Failed to serialize event, using toString fallback");
            return event.toString();
        }
    }
}
