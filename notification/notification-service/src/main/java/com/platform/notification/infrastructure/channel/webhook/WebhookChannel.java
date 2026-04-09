package com.platform.notification.infrastructure.channel.webhook;

import com.platform.notification.domain.notification.Notification;
import com.platform.notification.domain.webhook.WebhookDeliveryLog;
import com.platform.notification.domain.webhook.WebhookDeliveryLogRepository;
import com.platform.notification.domain.webhook.WebhookSubscription;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Recover;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Base64;

/**
 * Sends webhook POST requests with optional HMAC-SHA256 payload signing.
 * Delivery attempts are logged for observability and debugging.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WebhookChannel {

    private final RestTemplate restTemplate;
    private final WebhookDeliveryLogRepository deliveryLogRepository;

    @Retryable(
        retryFor = WebhookDeliveryException.class,
        maxAttempts = 3,
        backoff = @Backoff(delay = 3000, multiplier = 2.0)
    )
    public void deliver(Notification notification, WebhookSubscription subscription) {
        log.info("Delivering webhook for notification [{}] to URL [{}]",
                notification.getId(), subscription.getUrl());

        HttpHeaders headers = buildHeaders(notification, subscription);
        HttpEntity<String> request = new HttpEntity<>(notification.getPayload(), headers);

        long start = System.currentTimeMillis();
        try {
            ResponseEntity<String> response = restTemplate.exchange(
                    subscription.getUrl(), HttpMethod.POST, request, String.class);

            long duration = System.currentTimeMillis() - start;
            logDelivery(notification, subscription, response.getStatusCode().value(),
                    response.getBody(), null, duration);

            if (!response.getStatusCode().is2xxSuccessful()) {
                throw new WebhookDeliveryException(
                        "Webhook endpoint returned non-2xx: " + response.getStatusCode());
            }

            log.info("Webhook delivered successfully in [{}ms] with status [{}]",
                    duration, response.getStatusCode());

        } catch (HttpClientErrorException ex) {
            long duration = System.currentTimeMillis() - start;
            logDelivery(notification, subscription, ex.getStatusCode().value(),
                    ex.getResponseBodyAsString(), ex.getMessage(), duration);
            // 4xx errors are client errors — don't retry, re-throw as delivery exception
            throw new WebhookDeliveryException("Client error from webhook endpoint: " + ex.getMessage(), ex);
        } catch (Exception ex) {
            long duration = System.currentTimeMillis() - start;
            logDelivery(notification, subscription, null, null, ex.getMessage(), duration);
            throw new WebhookDeliveryException("Webhook delivery failed: " + ex.getMessage(), ex);
        }
    }

    @Recover
    public void recover(WebhookDeliveryException ex, Notification notification, WebhookSubscription subscription) {
        log.error("All webhook retry attempts exhausted for notification [{}] to [{}]: {}",
                notification.getId(), subscription.getUrl(), ex.getMessage());
        throw ex; // Let the caller (processor) mark notification as FAILED
    }

    private HttpHeaders buildHeaders(Notification notification, WebhookSubscription subscription) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Platform-Event-Type", notification.getEventType());
        headers.set("X-Platform-Event-Id", notification.getEventId());
        headers.set("X-Platform-Timestamp", Instant.now().toString());

        if (subscription.getSecret() != null && !subscription.getSecret().isBlank()) {
            String signature = computeHmacSha256(notification.getPayload(), subscription.getSecret());
            headers.set("X-Platform-Signature", "sha256=" + signature);
        }

        return headers;
    }

    private String computeHmacSha256(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec keySpec = new SecretKeySpec(
                    secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(keySpec);
            byte[] hmac = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hmac);
        } catch (Exception e) {
            log.warn("Failed to compute HMAC signature: {}", e.getMessage());
            return "";
        }
    }

    private void logDelivery(Notification notification, WebhookSubscription subscription,
                              Integer statusCode, String responseBody, String errorMessage,
                              long durationMs) {
        WebhookDeliveryLog log = WebhookDeliveryLog.builder()
                .notificationId(notification.getId())
                .webhookSubscriptionId(subscription.getId())
                .httpStatusCode(statusCode)
                .responseBody(truncate(responseBody, 2000))
                .errorMessage(truncate(errorMessage, 1000))
                .durationMs(durationMs)
                .attemptedAt(LocalDateTime.now())
                .build();
        deliveryLogRepository.save(log);
    }

    private String truncate(String value, int maxLength) {
        if (value == null) return null;
        return value.length() > maxLength ? value.substring(0, maxLength) + "..." : value;
    }
}
