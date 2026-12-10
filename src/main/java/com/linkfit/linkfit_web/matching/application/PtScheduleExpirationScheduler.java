package com.linkfit.linkfit_web.matching.application;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PtScheduleExpirationScheduler {

    private final PtScheduleService ptScheduleService;

    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    public void expireSchedules() {
        ptScheduleService.expirePendingSchedules();
    }
}
