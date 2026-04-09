package com.platform.api.infrastructure.messaging;

import com.platform.api.domain.event.DomainEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Publishes domain events to RabbitMQ topic exchange.
 * Publishing is done asynchronously to avoid blocking the main transaction.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EventPublisher {

    private final RabbitTemplate rabbitTemplate;

    @Value("${app.rabbitmq.exchange}")
    private String exchange;

    @Async
    public void publish(String routingKey, DomainEvent event) {
        try {
            log.info("Publishing event [{}] with routing key [{}]", event.getEventType(), routingKey);
            rabbitTemplate.convertAndSend(exchange, routingKey, event);
            log.debug("Event [{}] published successfully", event.getEventId());
        } catch (Exception e) {
            log.error("Failed to publish event [{}]: {}", event.getEventType(), e.getMessage(), e);
            // In production: use an outbox pattern or a dead-letter queue for reliability
        }
    }
}
