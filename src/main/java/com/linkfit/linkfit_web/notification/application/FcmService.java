package com.linkfit.linkfit_web.notification.application;

public interface FcmService {
    void sendPushNotification(Long userId, Long notificationId, String title, String body, String deepLinkUrl);
}
