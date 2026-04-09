package com.platform.notification.application.webhook.mapper;

import com.platform.notification.application.webhook.dto.WebhookDtos;
import com.platform.notification.domain.webhook.WebhookSubscription;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface WebhookSubscriptionMapper {

    @Mapping(target = "eventTypes", expression = "java(subscription.getEventTypeList())")
    WebhookDtos.SubscriptionResponse toResponse(WebhookSubscription subscription);
}
