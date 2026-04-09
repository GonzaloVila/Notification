package com.platform.notification.infrastructure.messaging.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import java.time.Instant;

/**
 * Generic inbound event envelope.
 * We use a flexible model here — only deserialize fields we need
 * so the service is resilient to new event fields being added upstream.
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class InboundEvent {
    private String eventId;
    private String eventType;
    private Instant occurredAt;
    private String aggregateId;

    // UserRegisteredEvent fields
    private String email;
    private String firstName;
    private String lastName;

    // PasswordChangedEvent — email is reused above
}
