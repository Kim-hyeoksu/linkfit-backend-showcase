package com.linkfit.linkfit_web.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PtScheduleTimeConfig {

    @Bean
    public Clock ptScheduleClock() {
        return Clock.system(ZoneId.of("Asia/Seoul"));
    }
}
