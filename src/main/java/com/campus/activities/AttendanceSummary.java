package com.campus.activities;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record AttendanceSummary(long registered, long attended) {
    public long absent() {
        return registered - attended;
    }

    public BigDecimal percentage() {
        return registered == 0 ? null : BigDecimal.valueOf(attended).movePointRight(2)
                .divide(BigDecimal.valueOf(registered), 2, RoundingMode.HALF_UP);
    }

    public String rate() {
        return registered == 0 ? "—" : percentage().toPlainString() + "%";
    }
}
