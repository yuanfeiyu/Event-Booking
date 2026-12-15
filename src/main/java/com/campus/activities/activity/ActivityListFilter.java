package com.campus.activities.activity;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.Locale;
import java.util.Set;

import org.springframework.format.annotation.DateTimeFormat;

record ActivityListFilter(
        String title,
        String sort,
        String direction,
        Integer page,
        Activity.Status status,
        Long typeId,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {

    private static final Set<String> SORTS = Set.of("start", "published", "registrations");
    private static final Set<String> DIRECTIONS = Set.of("asc", "desc");

    boolean validOrder() {
        return (sort == null || sort.isEmpty() || SORTS.contains(sort))
                && (direction == null || direction.isEmpty() || DIRECTIONS.contains(direction));
    }

    boolean hasCriteria() {
        return (title != null && !title.isBlank()) || status != null || typeId != null || fromDate != null || toDate != null;
    }

    boolean hasReversedDates() {
        return fromDate != null && toDate != null && fromDate.isAfter(toDate);
    }

    Comparator<Activity> order() {
        boolean ascending = "asc".equals(direction);
        Comparator<Activity> result;
        if ("published".equals(sort)) {
            Comparator<java.time.LocalDateTime> dateOrder = ascending ? Comparator.naturalOrder() : Comparator.reverseOrder();
            result = Comparator.comparing(Activity::publishedAt, Comparator.nullsLast(dateOrder));
        } else {
            result = "registrations".equals(sort) ? Comparator.comparingLong(Activity::registrationCount)
                    : Comparator.comparing(Activity::startsAt);
            if (!ascending) {
                result = result.reversed();
            }
        }
        return result.thenComparing(Comparator.comparingLong(Activity::id).reversed());
    }

    boolean matches(Activity activity, Activity.Status currentStatus) {
        LocalDate startsOn = activity.startsAt().toLocalDate();
        return (title == null || activity.title().toLowerCase(Locale.ROOT).contains(title.strip().toLowerCase(Locale.ROOT)))
                && (status == null || status == currentStatus)
                && (typeId == null || typeId == activity.typeId())
                && (fromDate == null || !startsOn.isBefore(fromDate))
                && (toDate == null || !startsOn.isAfter(toDate));
    }
}
