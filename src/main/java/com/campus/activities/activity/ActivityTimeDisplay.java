package com.campus.activities.activity;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.temporal.ChronoField;
import java.util.Locale;

import org.springframework.stereotype.Component;

@Component
class ActivityTimeDisplay {

    private static final DateTimeFormatter MINUTES = DateTimeFormatter.ofPattern("yyyy年MM月dd日 HH:mm", Locale.ROOT);
    private static final DateTimeFormatter PRECISE = new DateTimeFormatterBuilder()
            .appendPattern("yyyy年MM月dd日 HH:mm:ss")
            .appendFraction(ChronoField.NANO_OF_SECOND, 0, 6, true)
            .toFormatter(Locale.ROOT);

    public String format(LocalDateTime time) {
        return (time.getSecond() == 0 && time.getNano() == 0 ? MINUTES : PRECISE).format(time);
    }
}
