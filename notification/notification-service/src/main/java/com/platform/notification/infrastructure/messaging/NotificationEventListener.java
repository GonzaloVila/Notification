package com.platform.notification.infrastructure.messaging;

import com.platform.notification.application.notification.service.NotificationProcessor;
import com.platform.notification.infrastructure.messaging.events.InboundEvent;
import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Listens to platform event queues and delegates to the NotificationProcessor.
 * Manual ACK ensures messages are re-queued or sent to DLQ on processing failure.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationEventListener {

    private final NotificationProcessor processor;

    @RabbitListener(queues = "${app.rabbitmq.queues.email-notifications}",
                    containerFactory = "rabbitListenerContainerFactory")
    public void onEmailNotification(
            InboundEvent event,
            Channel channel,
            @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) throws IOException {

        log.info("Received email event [{}] id=[{}]", event.getEventType(), event.getEventId());
        try {
            processor.processEmailEvent(event);
            channel.basicAck(deliveryTag, false);
        } catch (Exception ex) {
            log.error("Failed to process email event [{}]: {}", event.getEventType(), ex.getMessage(), ex);
            // requeue=false routes to DLQ
            channel.basicNack(deliveryTag, false, false);
        }
    }

    @RabbitListener(queues = "${app.rabbitmq.queues.webhook-notifications}",
                    containerFactory = "rabbitListenerContainerFactory")
    public void onWebhookNotification(
            InboundEvent event,
            Channel channel,
            @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) throws IOException {

        log.info("Received webhook event [{}] id=[{}]", event.getEventType(), event.getEventId());
        try {
            processor.processWebhookEvent(event);
            channel.basicAck(deliveryTag, false);
        } catch (Exception ex) {
            log.error("Failed to process webhook event [{}]: {}", event.getEventType(), ex.getMessage(), ex);
            channel.basicNack(deliveryTag, false, false);
        }
    }
}
