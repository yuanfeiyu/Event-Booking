package com.campus.activities.attendance;

import java.time.LocalDateTime;

enum AttendanceWindow {
    NOT_STARTED("签到未开始"),
    OPEN("签到中"),
    ENDED("签到已结束");

    private final String label;

    AttendanceWindow(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    static LocalDateTime opensAt(LocalDateTime activityStart) {
        return activityStart.minusMinutes(30);
    }

    static AttendanceWindow at(LocalDateTime activityStart, LocalDateTime activityEnd, LocalDateTime now) {
        if (now.isBefore(opensAt(activityStart))) {
            return NOT_STARTED;
        }
        return now.isBefore(activityEnd) ? OPEN : ENDED;
    }
}
