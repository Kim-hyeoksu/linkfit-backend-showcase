package com.linkfit.linkfit_web.user.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class DietGoal {

    @Column(name = "goal_calories")
    private Integer calories;

    @Column(name = "goal_carbohydrate")
    private Integer carbohydrate;

    @Column(name = "goal_protein")
    private Integer protein;

    @Column(name = "goal_fat")
    private Integer fat;

    public static DietGoal empty() {
        return new DietGoal(null, null, null, null);
    }
}
