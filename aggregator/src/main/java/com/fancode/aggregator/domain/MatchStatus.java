package com.fancode.aggregator.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Arrays;

public enum MatchStatus {
    SCHEDULED("scheduled"),
    LIVE("live"),
    INNINGS_BREAK("innings_break"),
    COMPLETED("completed"),
    ABANDONED("abandoned");

    private final String value;

    MatchStatus(String value) {
        this.value = value;
    }

    @JsonValue
    public String value() {
        return value;
    }

    @JsonCreator
    public static MatchStatus fromValue(String value) {
        return Arrays.stream(values())
                .filter(s -> s.value.equals(value))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown match status: " + value));
    }
}
