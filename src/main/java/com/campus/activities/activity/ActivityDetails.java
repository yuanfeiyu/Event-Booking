package com.campus.activities.activity;

record ActivityDetails(String title, long typeId, String description, String venue, ActivitySchedule schedule,
        int capacity) {

    ActivityDetails {
        if (!schedule.violations().isEmpty()) {
            throw new IllegalArgumentException("Activity details require a valid schedule");
        }
    }
}
