package com.campus.activities.activity;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;

record RosterFilter(Long activityId, String title, String name, String mobile, Long collegeId,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
        Boolean attended, Integer page) {

    static RosterFilter forActivity(long id, Boolean attended, int page) {
        return new RosterFilter(id, null, null, null, null, null, null, attended, page);
    }

    boolean reversed() {
        return fromDate != null && toDate != null && fromDate.isAfter(toDate);
    }
}
