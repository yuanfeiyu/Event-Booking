package com.campus.activities.activity;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;

record ActivityListFilter(
        Activity.Status status,
        Long typeId,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {

    boolean hasCriteria() {
        return status != null || typeId != null || fromDate != null || toDate != null;
    }

    boolean hasReversedDates() {
        return fromDate != null && toDate != null && fromDate.isAfter(toDate);
    }

    boolean matches(Activity activity, Activity.Status currentStatus) {
        LocalDate startsOn = activity.startsAt().toLocalDate();
        return (status == null || status == currentStatus)
                && (typeId == null || typeId == activity.typeId())
                && (fromDate == null || !startsOn.isBefore(fromDate))
                && (toDate == null || !startsOn.isAfter(toDate));
    }
}
