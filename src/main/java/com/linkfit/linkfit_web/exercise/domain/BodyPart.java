package com.linkfit.linkfit_web.exercise.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum BodyPart {
    CHEST("가슴"),
    BACK("등"),
    LEGS("하체"),
    SHOULDERS("어깨"),
    ARMS("팔"),
    ABS("복근"),
    CARDIO("유산소"),
    BICEPS("이두"),
    TRICEPS("삼두");

    private final String displayName;

    @JsonCreator
    public static BodyPart fromString(String value) {
        if (value == null) {
            return null;
        }
        String upperValue = value.trim().toUpperCase();
        try {
            return BodyPart.valueOf(upperValue);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                "Invalid bodyPart value: '" + value + "'. Allowed values: " + 
                String.join(", ", java.util.Arrays.stream(BodyPart.values())
                    .map(Enum::name)
                    .toArray(String[]::new))
            );
        }
    }

    @JsonValue
    public String toJson() {
        return this.name();
    }
}
