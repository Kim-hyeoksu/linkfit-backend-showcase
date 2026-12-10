package com.linkfit.linkfit_web.notification.application;

import com.linkfit.linkfit_web.notification.domain.Notification;
import com.linkfit.linkfit_web.notification.domain.NotificationRepository;
import com.linkfit.linkfit_web.notification.dto.PushNotificationEvent;
import com.linkfit.linkfit_web.user.domain.User;
import com.linkfit.linkfit_web.user.domain.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationEventListener {

    private final FcmService fcmService;
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT) // 🔒 부모 트랜잭션 커밋 완료 후 비동기 기동 보장
    public void handlePushNotificationEvent(PushNotificationEvent event) {
        log.info("Received PushNotificationEvent for userId: {}", event.getUserId());
        Optional<User> userOpt = userRepository.findById(event.getUserId());
        if (userOpt.isEmpty()) {
            log.warn("User not found for userId: {}", event.getUserId());
            return;
        }

        User user = userOpt.get();

        // 1. 데이터베이스에 인앱 알림 내역 저장 (항상 저장)
        Notification notification = Notification.builder()
                .user(user)
                .type(event.getType())
                .title(event.getTitle())
                .body(event.getBody())
                .deepLink(event.getDeepLink())
                .build();
        notificationRepository.save(notification);

        // 2. 사용자 푸시 알림 설정이 켜져 있는 경우에만 FCM 푸시 발송
        if (user.isPushEnabled()) {
            try {
                fcmService.sendPushNotification(user.getId(), notification.getId(), event.getTitle(), event.getBody(), event.getDeepLink());
                log.info("Successfully sent push notification to user {}", user.getId());
            } catch (Exception e) {
                log.error("Failed to send push notification to user {}: {}", user.getId(), e.getMessage());
            }
        } else {
            log.info("User {} has push notifications disabled. Skipping FCM push.", user.getId());
        }
    }
}
