package com.platform.notification.domain.webhook;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface WebhookSubscriptionRepository extends JpaRepository<WebhookSubscription, Long> {
    List<WebhookSubscription> findByActiveTrue();
    List<WebhookSubscription> findByUserIdAndActiveTrue(Long userId);
    List<WebhookSubscription> findByActiveTrueAndEventTypesContaining(String eventType);
}
