package com.platform.api.domain.event;

import com.fasterxml.jackson.annotation.JsonTypeName;
import lombok.*;
import lombok.experimental.SuperBuilder;

/**
 * Published when a new user successfully registers.
 */
@JsonTypeName("UserRegisteredEvent")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class UserRegisteredEvent extends DomainEvent {

    private String email;
    private String firstName;
    private String lastName;

    public static UserRegisteredEvent of(Long userId, String email, String firstName, String lastName) {
        UserRegisteredEvent event = new UserRegisteredEvent(email, firstName, lastName);
        event.setEventType("UserRegisteredEvent");
        event.setAggregateId(String.valueOf(userId));
        return event;
    }
}
