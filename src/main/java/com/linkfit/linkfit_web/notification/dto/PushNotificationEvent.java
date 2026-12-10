package com.linkfit.linkfit_web.notification.dto;

import com.linkfit.linkfit_web.notification.domain.NotificationType;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class PushNotificationEvent {
    private Long userId;
    private NotificationType type;
    private String title;
    private String body;
    private String deepLink;
}
