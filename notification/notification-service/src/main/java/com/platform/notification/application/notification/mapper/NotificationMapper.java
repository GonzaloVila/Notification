package com.platform.notification.application.notification.mapper;

import com.platform.notification.application.notification.dto.NotificationDtos;
import com.platform.notification.domain.notification.Notification;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface NotificationMapper {
    NotificationDtos.NotificationResponse toResponse(Notification notification);
}
