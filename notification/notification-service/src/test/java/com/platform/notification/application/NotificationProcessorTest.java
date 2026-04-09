package com.platform.notification.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.notification.application.notification.service.NotificationProcessor;
import com.platform.notification.domain.notification.Notification;
import com.platform.notification.domain.notification.NotificationRepository;
import com.platform.notification.domain.notification.NotificationStatus;
import com.platform.notification.domain.notification.NotificationType;
import com.platform.notification.domain.webhook.WebhookSubscription;
import com.platform.notification.domain.webhook.WebhookSubscriptionRepository;
import com.platform.notification.infrastructure.channel.email.EmailChannel;
import com.platform.notification.infrastructure.channel.email.EmailDeliveryException;
import com.platform.notification.infrastructure.channel.webhook.WebhookChannel;
import com.platform.notification.infrastructure.messaging.events.InboundEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("NotificationProcessor unit tests")
class NotificationProcessorTest {

    @Mock private NotificationRepository notificationRepository;
    @Mock private WebhookSubscriptionRepository webhookSubscriptionRepository;
    @Mock private EmailChannel emailChannel;
    @Mock private WebhookChannel webhookChannel;

    @InjectMocks
    private NotificationProcessor processor;

    private final ObjectMapper objectMapper = new ObjectMapper()
            .findAndRegisterModules();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(processor, "maxRetries", 3);
        ReflectionTestUtils.setField(processor, "objectMapper", objectMapper);
    }

    private InboundEvent buildEvent(String type) {
        InboundEvent event = new InboundEvent();
        event.setEventId("evt-001");
        event.setEventType(type);
        event.setOccurredAt(Instant.now());
        event.setAggregateId("1");
        event.setEmail("alice@example.com");
        event.setFirstName("Alice");
        event.setLastName("Smith");
        return event;
    }

    @Test
    @DisplayName("processEmailEvent() — saves PENDING notification then marks SENT on success")
    void processEmailEvent_success() {
        InboundEvent event = buildEvent("UserRegisteredEvent");

        Notification saved = Notification.builder()
                .id(1L).type(NotificationType.EMAIL)
                .recipient("alice@example.com")
                .status(NotificationStatus.PENDING)
                .retryCount(0).payload("{}").build();

        when(notificationRepository.save(any())).thenReturn(saved);
        doNothing().when(emailChannel).send(any());

        processor.processEmailEvent(event);

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository, atLeast(2)).save(captor.capture());

        // Last save should reflect SENT status
        Notification lastSaved = captor.getAllValues().get(captor.getAllValues().size() - 1);
        assertThat(lastSaved.getStatus()).isEqualTo(NotificationStatus.SENT);
    }

    @Test
    @DisplayName("processEmailEvent() — increments retryCount on failure when retries remain")
    void processEmailEvent_failure_incrementsRetry() {
        InboundEvent event = buildEvent("UserRegisteredEvent");

        Notification saved = Notification.builder()
                .id(1L).type(NotificationType.EMAIL)
                .recipient("alice@example.com")
                .status(NotificationStatus.PENDING)
                .retryCount(0).payload("{}").build();

        when(notificationRepository.save(any())).thenReturn(saved);
        doThrow(new EmailDeliveryException("SMTP failure", new RuntimeException()))
                .when(emailChannel).send(any());

        processor.processEmailEvent(event);

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository, atLeast(2)).save(captor.capture());

        Notification lastSaved = captor.getAllValues().get(captor.getAllValues().size() - 1);
        // Should be PENDING still (retry scheduled), not FAILED yet (retryCount 1 < maxRetries 3)
        assertThat(lastSaved.getRetryCount()).isEqualTo(1);
        assertThat(lastSaved.getStatus()).isEqualTo(NotificationStatus.PENDING);
    }

    @Test
    @DisplayName("processEmailEvent() — marks FAILED when max retries exhausted")
    void processEmailEvent_markedFailed_onMaxRetries() {
        InboundEvent event = buildEvent("UserRegisteredEvent");

        Notification saved = Notification.builder()
                .id(1L).type(NotificationType.EMAIL)
                .recipient("alice@example.com")
                .status(NotificationStatus.PENDING)
                .retryCount(3).payload("{}").build(); // already at max

        when(notificationRepository.save(any())).thenReturn(saved);
        doThrow(new EmailDeliveryException("SMTP failure", new RuntimeException()))
                .when(emailChannel).send(any());

        processor.processEmailEvent(event);

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository, atLeast(2)).save(captor.capture());

        Notification lastSaved = captor.getAllValues().get(captor.getAllValues().size() - 1);
        assertThat(lastSaved.getStatus()).isEqualTo(NotificationStatus.FAILED);
        assertThat(lastSaved.getErrorMessage()).isNotNull();
    }

    @Test
    @DisplayName("processWebhookEvent() — skips when no subscriptions match")
    void processWebhookEvent_noSubscriptions_skips() {
        InboundEvent event = buildEvent("UserRegisteredEvent");

        when(webhookSubscriptionRepository.findByActiveTrueAndEventTypesContaining("UserRegisteredEvent"))
                .thenReturn(List.of());

        processor.processWebhookEvent(event);

        verify(notificationRepository, never()).save(any());
        verify(webhookChannel, never()).deliver(any(), any());
    }

    @Test
    @DisplayName("processWebhookEvent() — delivers to all matching subscriptions")
    void processWebhookEvent_deliversToAllSubscriptions() {
        InboundEvent event = buildEvent("UserRegisteredEvent");

        WebhookSubscription sub1 = WebhookSubscription.builder()
                .id(1L).userId(10L).url("https://hook1.example.com")
                .eventTypes("UserRegisteredEvent").active(true).build();
        WebhookSubscription sub2 = WebhookSubscription.builder()
                .id(2L).userId(20L).url("https://hook2.example.com")
                .eventTypes("UserRegisteredEvent").active(true).build();

        Notification saved = Notification.builder()
                .id(1L).type(NotificationType.WEBHOOK)
                .recipient("https://hook1.example.com")
                .status(NotificationStatus.PENDING)
                .retryCount(0).payload("{}").build();

        when(webhookSubscriptionRepository.findByActiveTrueAndEventTypesContaining("UserRegisteredEvent"))
                .thenReturn(List.of(sub1, sub2));
        when(notificationRepository.save(any())).thenReturn(saved);
        doNothing().when(webhookChannel).deliver(any(), any());

        processor.processWebhookEvent(event);

        verify(webhookChannel, times(2)).deliver(any(), any());
    }

    @Test
    @DisplayName("processEmailEvent() — skips when event has no email")
    void processEmailEvent_noEmail_skips() {
        InboundEvent event = buildEvent("UserRegisteredEvent");
        event.setEmail(null);

        processor.processEmailEvent(event);

        verify(notificationRepository, never()).save(any());
        verify(emailChannel, never()).send(any());
    }
}
