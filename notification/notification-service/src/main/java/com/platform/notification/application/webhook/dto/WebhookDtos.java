package com.platform.notification.application.webhook.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

public final class WebhookDtos {

    private WebhookDtos() {}

    @Data
    public static class CreateSubscriptionRequest {
        @NotBlank(message = "URL is required")
        @Pattern(regexp = "https?://.+", message = "URL must start with http:// or https://")
        @Size(max = 2048)
        private String url;

        /** Optional HMAC secret for payload signing */
        @Size(max = 255)
        private String secret;

        @NotEmpty(message = "At least one event type is required")
        private List<String> eventTypes;
    }

    @Data
    public static class UpdateSubscriptionRequest {
        @Pattern(regexp = "https?://.+", message = "URL must start with http:// or https://")
        @Size(max = 2048)
        private String url;

        @Size(max = 255)
        private String secret;

        private List<String> eventTypes;

        private Boolean active;
    }

    @Data
    @Builder
    public static class SubscriptionResponse {
        private Long id;
        private Long userId;
        private String url;
        private List<String> eventTypes;
        private boolean active;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }
}
