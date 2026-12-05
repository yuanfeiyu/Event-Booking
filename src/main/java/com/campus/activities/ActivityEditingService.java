package com.campus.activities;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class ActivityEditingService {

    private final ActivityRepository activities;
    private final RegistrationRepository registrations;

    ActivityEditingService(ActivityRepository activities, RegistrationRepository registrations) {
        this.activities = activities;
        this.registrations = registrations;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    Result update(long activityId, ActivityForm form, ActivityMaterials materials) {
        // Registration and attendance also lock this activity row before their checks and writes.
        var locked = activities.lockForEdit(activityId);
        if (locked.isEmpty()) {
            return new Result(Status.MISSING, 0);
        }
        var previous = locked.get();
        if (!previous.scheduleMatches(form) && activities.hasAttendance(activityId)) {
            return new Result(Status.SCHEDULE_LOCKED, 0);
        }

        long registered = registrations.count(activityId);
        if (form.capacity() < registered) {
            return new Result(Status.CAPACITY_TOO_LOW, registered);
        }

        activities.update(activityId, form, materials);
        return new Result(Status.UPDATED, registered);
    }

    enum Status {
        UPDATED,
        MISSING,
        SCHEDULE_LOCKED,
        CAPACITY_TOO_LOW
    }

    record Result(Status status, long registrationCount) {}
}
