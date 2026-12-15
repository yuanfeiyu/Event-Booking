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

    Page find(ActivityListFilter filter) {
        LocalDateTime now = CampusTime.now(clock);
        var filtered = activities.list().stream()
                .filter(activity -> filter.matches(activity, activity.statusAt(now)))
                .sorted(filter.order()).toList();
        int pages = Math.max(1, Math.ceilDiv(filtered.size(), 10));
        int page = filter.page() == null ? 1 : Math.clamp(filter.page(), 1, pages);
        var items = filtered.stream().skip((page - 1L) * 10).limit(10)
                .map(activity -> new Entry(activity, activity.statusAt(now), activity.canPublishAt(now),
                        activity.canSharePosterAt(now)))
                .toList();
        return new Page(items, page, pages, filtered.size());
    }

    record Page(List<Entry> items, int number, int pages, int total) {}

    record Entry(Activity activity, Activity.Status status, boolean canPublish, boolean canSharePoster) {}
}
