package com.linkfit.linkfit_web.matching.domain;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum MatchingStatus {
    PENDING("수락대기"),
    ACCEPTED("매칭중"),
    TERMINATED("매칭종료");

    private final String description;
}
