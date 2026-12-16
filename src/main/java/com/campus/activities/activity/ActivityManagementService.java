package com.campus.activities.activity;

import java.time.Clock;

import com.campus.activities.CampusTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class ActivityManagementService {

    private final ActivityRepository activities;
    private final Clock clock;

    ActivityManagementService(ActivityRepository activities, Clock clock) {
        this.activities = activities;
        this.clock = clock;
    }

    void createDraft(ActivityDetails details, ActivityMaterials materials) {
        activities.create(details, materials);
    }

    PublishResult publish(long id) {
        if (activities.publish(id, CampusTime.now(clock))) {
            return PublishResult.PUBLISHED;
        }
        return activities.findActive(id)
                .map(activity -> activity.publishedAt() == null
                        ? PublishResult.DEADLINE_PASSED : PublishResult.ALREADY_PUBLISHED)
                .orElse(PublishResult.MISSING);
    }

    boolean delete(long id) {
        return activities.markDeleted(id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    EditResult update(long activityId, ActivityDetails details, ActivityMaterials materials) {
        // Registration and attendance also lock this activity row before their checks and writes.
        var locked = activities.lockForEdit(activityId);
        if (locked.isEmpty()) {
            return new EditResult(EditStatus.MISSING, 0);
        }
        var result = validateEdit(activityId, ActivitySchedule.of(locked.get()), details);
        if (result.status() == EditStatus.ACCEPTED) {
            activities.update(activityId, details, materials);
        }
        return result;
    }

    EditResult previewEdit(Activity previous, ActivityDetails details) {
        var schedule = new ActivitySchedule(previous.startsAt(), previous.endsAt(), previous.registrationDeadline());
        return validateEdit(previous.id(), schedule, details);
    }

    private EditResult validateEdit(long activityId, ActivitySchedule previous, ActivityDetails details) {
        if (!previous.equals(details.schedule()) && activities.hasAttendance(activityId)) {
            return new EditResult(EditStatus.SCHEDULE_LOCKED, 0);
        }

        long registered = activities.registrationCount(activityId);
        if (details.capacity() < registered) {
            return new EditResult(EditStatus.CAPACITY_TOO_LOW, registered);
        }

        return new EditResult(EditStatus.ACCEPTED, registered);
    }

    enum PublishResult { PUBLISHED, DEADLINE_PASSED, ALREADY_PUBLISHED, MISSING }

    enum EditStatus {
        ACCEPTED,
        MISSING,
        SCHEDULE_LOCKED,
        CAPACITY_TOO_LOW
    }

    record EditResult(EditStatus status, long registrationCount) {}
}
