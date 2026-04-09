package com.platform.notification.domain.webhook;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface WebhookDeliveryLogRepository extends JpaRepository<WebhookDeliveryLog, Long> {
    Page<WebhookDeliveryLog> findByNotificationId(Long notificationId, Pageable pageable);
    Page<WebhookDeliveryLog> findByWebhookSubscriptionId(Long subscriptionId, Pageable pageable);
}
