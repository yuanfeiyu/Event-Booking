package com.campus.activities.registration;

import java.time.Clock;

import com.campus.activities.CampusTime;
import com.campus.activities.activity.ActivityAccess;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class RegistrationService {

    private final ActivityAccess activities;
    private final RegistrationRepository registrations;
    private final Clock clock;

    RegistrationService(ActivityAccess activities, RegistrationRepository registrations, Clock clock) {
        this.activities = activities;
        this.registrations = registrations;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    Outcome register(String publicId, RegistrationSubmission submission) {
        // Keep the activity locked through the capacity check and insert, even for its first registration.
        var window = activities.lockPublishedActivity(publicId);
        if (window.isEmpty()) {
            return Outcome.UNAVAILABLE;
        }
        var activity = window.get();
        var now = CampusTime.now(clock);
        if (!registrations.hasCollege(submission.collegeId())) {
            return Outcome.UNKNOWN_COLLEGE;
        }
        if (registrations.findId(activity.activityId(), submission.mobile()).isPresent()) {
            return Outcome.ALREADY_REGISTERED;
        }
        if (!now.isBefore(activity.registrationDeadline())) {
            return Outcome.CLOSED;
        }
        if (activities.registrationCount(activity.activityId()) >= activity.capacity()) {
            return Outcome.FULL;
        }

        registrations.save(activity.activityId(), submission, now);
        return Outcome.REGISTERED;
    }

    enum Outcome {
        REGISTERED,
        ALREADY_REGISTERED,
        FULL,
        CLOSED,
        UNKNOWN_COLLEGE,
        UNAVAILABLE
    }
}
