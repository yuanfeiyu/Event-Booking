package com.campus.activities;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

public final class CampusTime {

    static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private CampusTime() {}

    public static LocalDateTime now(Clock clock) {
        return at(clock.instant());
    }

    public static LocalDateTime at(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZONE).truncatedTo(ChronoUnit.MICROS);
    }
}
