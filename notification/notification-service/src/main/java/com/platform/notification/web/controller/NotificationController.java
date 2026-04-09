package com.platform.notification.web.controller;

import com.platform.notification.application.notification.dto.NotificationDtos;
import com.platform.notification.application.notification.service.NotificationQueryService;
import com.platform.notification.domain.notification.NotificationStatus;
import com.platform.notification.domain.notification.NotificationType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@Tag(name = "Notifications", description = "Query notification history and status")
public class NotificationController {

    private final NotificationQueryService queryService;

    @GetMapping
    @Operation(summary = "List all notifications (paginated)")
    public Page<NotificationDtos.NotificationResponse> list(@PageableDefault(size = 20) Pageable pageable) {
        return queryService.findAll(pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get notification by ID")
    public NotificationDtos.NotificationResponse getById(@PathVariable Long id) {
        return queryService.findById(id);
    }

    @GetMapping("/status/{status}")
    @Operation(summary = "Filter notifications by status")
    public Page<NotificationDtos.NotificationResponse> byStatus(
            @PathVariable NotificationStatus status,
            @PageableDefault(size = 20) Pageable pageable) {
        return queryService.findByStatus(status, pageable);
    }

    @GetMapping("/type/{type}")
    @Operation(summary = "Filter notifications by type")
    public Page<NotificationDtos.NotificationResponse> byType(
            @PathVariable NotificationType type,
            @PageableDefault(size = 20) Pageable pageable) {
        return queryService.findByType(type, pageable);
    }
}
