package com.campus.activities;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class AttendanceRate {
    private AttendanceRate() {}

    public static String format(long attended, long registered) {
        return registered == 0 ? "—" : BigDecimal.valueOf(attended).movePointRight(2)
                .divide(BigDecimal.valueOf(registered), 2, RoundingMode.HALF_UP).toPlainString() + "%";
    }
}
