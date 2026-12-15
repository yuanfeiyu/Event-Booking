package com.campus.activities.activity;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import com.campus.activities.CampusTime;

import org.springframework.stereotype.Component;

@Component
class ActivityListQuery {

    private final ActivityRepository activities;
    private final Clock clock;

    ActivityListQuery(ActivityRepository activities, Clock clock) {
        this.activities = activities;
        this.clock = clock;
    }

    List<Entry> find(ActivityListFilter filter) {
        LocalDateTime now = CampusTime.now(clock);
        return activities.list().stream()
                .map(activity -> new Entry(activity, activity.statusAt(now), activity.canPublishAt(now),
                        activity.canSharePosterAt(now)))
                .filter(item -> filter.matches(item.activity(), item.status()))
                .toList();
    }

    record Entry(Activity activity, Activity.Status status, boolean canPublish, boolean canSharePoster) {}
}
