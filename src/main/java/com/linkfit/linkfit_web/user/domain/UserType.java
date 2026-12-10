package com.linkfit.linkfit_web.user.domain;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum UserType {
    TRAINER("ROLE_TRAINER", "트레이너"),
    TRAINEE("ROLE_TRAINEE", "트레이니"),
    HEALTH_MASTER("ROLE_HEALTH_MASTER", "헬스마스터"),
    GUEST("ROLE_GUEST", "게스트");


    private final String key;
    private final String title;

}
