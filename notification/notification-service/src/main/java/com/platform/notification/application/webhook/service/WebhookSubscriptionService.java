package com.platform.notification.application.webhook.service;

import com.platform.notification.application.webhook.dto.WebhookDtos;
import com.platform.notification.application.webhook.mapper.WebhookSubscriptionMapper;
import com.platform.notification.domain.webhook.WebhookSubscription;
import com.platform.notification.domain.webhook.WebhookSubscriptionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookSubscriptionService {

    private final WebhookSubscriptionRepository subscriptionRepository;
    private final WebhookSubscriptionMapper subscriptionMapper;

    @Transactional
    public WebhookDtos.SubscriptionResponse create(Long userId, WebhookDtos.CreateSubscriptionRequest request) {
        WebhookSubscription subscription = WebhookSubscription.builder()
                .userId(userId)
                .url(request.getUrl())
                .secret(request.getSecret())
                .eventTypes(String.join(",", request.getEventTypes()))
                .active(true)
                .build();

        WebhookSubscription saved = subscriptionRepository.save(subscription);
        log.info("Webhook subscription [{}] created for user [{}] → [{}]",
                saved.getId(), userId, request.getUrl());
        return subscriptionMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<WebhookDtos.SubscriptionResponse> findByUser(Long userId) {
        return subscriptionRepository.findByUserIdAndActiveTrue(userId).stream()
                .map(subscriptionMapper::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public WebhookDtos.SubscriptionResponse findById(Long id) {
        return subscriptionRepository.findById(id)
                .map(subscriptionMapper::toResponse)
                .orElseThrow(() -> new RuntimeException("Webhook subscription not found: " + id));
    }

    @Transactional
    public WebhookDtos.SubscriptionResponse update(Long id, Long userId, WebhookDtos.UpdateSubscriptionRequest request) {
        WebhookSubscription subscription = subscriptionRepository.findById(id)
                .filter(s -> s.getUserId().equals(userId))
                .orElseThrow(() -> new RuntimeException("Webhook subscription not found or access denied: " + id));

        if (request.getUrl() != null) subscription.setUrl(request.getUrl());
        if (request.getSecret() != null) subscription.setSecret(request.getSecret());
        if (request.getEventTypes() != null && !request.getEventTypes().isEmpty()) {
            subscription.setEventTypes(String.join(",", request.getEventTypes()));
        }
        if (request.getActive() != null) subscription.setActive(request.getActive());

        WebhookSubscription saved = subscriptionRepository.save(subscription);
        log.info("Webhook subscription [{}] updated", id);
        return subscriptionMapper.toResponse(saved);
    }

    @Transactional
    public void delete(Long id, Long userId) {
        WebhookSubscription subscription = subscriptionRepository.findById(id)
                .filter(s -> s.getUserId().equals(userId))
                .orElseThrow(() -> new RuntimeException("Webhook subscription not found or access denied: " + id));

        subscription.setActive(false);
        subscriptionRepository.save(subscription);
        log.info("Webhook subscription [{}] deactivated", id);
    }
}
