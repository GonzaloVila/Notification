package com.platform.notification.web.controller;

import com.platform.notification.application.webhook.dto.WebhookDtos;
import com.platform.notification.application.webhook.service.WebhookSubscriptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/webhooks")
@RequiredArgsConstructor
@Tag(name = "Webhook Subscriptions", description = "Register and manage webhook endpoints")
public class WebhookSubscriptionController {

    private final WebhookSubscriptionService subscriptionService;

    // NOTE: In production, resolve userId from a JWT passed via internal header
    // or a shared auth library. For this demo we accept it as a query param.

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Register a new webhook subscription")
    public WebhookDtos.SubscriptionResponse create(
            @RequestParam Long userId,
            @Valid @RequestBody WebhookDtos.CreateSubscriptionRequest request) {
        return subscriptionService.create(userId, request);
    }

    @GetMapping
    @Operation(summary = "List active webhook subscriptions for a user")
    public List<WebhookDtos.SubscriptionResponse> list(@RequestParam Long userId) {
        return subscriptionService.findByUser(userId);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a webhook subscription by ID")
    public WebhookDtos.SubscriptionResponse getById(@PathVariable Long id) {
        return subscriptionService.findById(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a webhook subscription")
    public WebhookDtos.SubscriptionResponse update(
            @PathVariable Long id,
            @RequestParam Long userId,
            @Valid @RequestBody WebhookDtos.UpdateSubscriptionRequest request) {
        return subscriptionService.update(id, userId, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Deactivate a webhook subscription")
    public void delete(@PathVariable Long id, @RequestParam Long userId) {
        subscriptionService.delete(id, userId);
    }
}
