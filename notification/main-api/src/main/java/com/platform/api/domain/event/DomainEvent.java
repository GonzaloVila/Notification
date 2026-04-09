package com.platform.api.domain.event;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Base class for all domain events published to RabbitMQ.
 * The eventType discriminator allows consumers to deserialize correctly.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "eventType")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public abstract class DomainEvent {

    private String eventId = UUID.randomUUID().toString();
    private String eventType;
    private Instant occurredAt = Instant.now();
    private String aggregateId;
}
