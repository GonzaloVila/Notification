package com.platform.api.domain.event;

import com.fasterxml.jackson.annotation.JsonTypeName;
import lombok.*;

import java.time.Instant;

/**
 * Published when a user successfully changes their password.
 */
@JsonTypeName("PasswordChangedEvent")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PasswordChangedEvent extends DomainEvent {

    private String email;

    public static PasswordChangedEvent of(Long userId, String email) {
        PasswordChangedEvent event = new PasswordChangedEvent(email);
        event.setEventType("PasswordChangedEvent");
        event.setAggregateId(String.valueOf(userId));
        event.setOccurredAt(Instant.now());
        return event;
    }
}
