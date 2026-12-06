package com.campus.activities.activity;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.campus.activities.activity.ActivityAccess.LockedActivity;

record ActivitySchedule(LocalDateTime startsAt, LocalDateTime endsAt, LocalDateTime registrationDeadline) {

    private static final LocalDateTime FIRST_SUPPORTED_TIME = LocalDateTime.of(1000, 1, 1, 0, 0);
    private static final LocalDateTime LAST_SUPPORTED_TIME = LocalDateTime.of(9999, 12, 31, 23, 59, 59, 499_999_000);

    static ActivitySchedule of(LockedActivity activity) {
        return new ActivitySchedule(activity.startsAt(), activity.endsAt(), activity.registrationDeadline());
    }

    List<Violation> violations() {
        var errors = new ArrayList<Violation>();
        validateTime(errors, Part.START, startsAt);
        validateTime(errors, Part.END, endsAt);
        validateTime(errors, Part.DEADLINE, registrationDeadline);
        if (startsAt != null && endsAt != null && !startsAt.isBefore(endsAt)) {
            errors.add(new Violation(Part.END, Problem.END_BEFORE_OR_AT_START));
        }
        if (startsAt != null && registrationDeadline != null && registrationDeadline.isAfter(startsAt)) {
            errors.add(new Violation(Part.DEADLINE, Problem.DEADLINE_AFTER_START));
        }
        return errors;
    }

    private static void validateTime(List<Violation> errors, Part part, LocalDateTime time) {
        if (time == null) {
            return;
        }
        if (time.isBefore(FIRST_SUPPORTED_TIME) || time.isAfter(LAST_SUPPORTED_TIME)) {
            errors.add(new Violation(part, Problem.OUT_OF_RANGE));
        } else if (time.getNano() % 1_000 != 0) {
            errors.add(new Violation(part, Problem.PRECISION));
        }
    }

    enum Part { START, END, DEADLINE }

    enum Problem { OUT_OF_RANGE, PRECISION, END_BEFORE_OR_AT_START, DEADLINE_AFTER_START }

    record Violation(Part part, Problem problem) {}
}
