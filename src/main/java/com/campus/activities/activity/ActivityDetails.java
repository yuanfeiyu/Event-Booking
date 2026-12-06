package com.campus.activities.activity;

record ActivityDetails(String title, long typeId, String description, String venue, ActivitySchedule schedule,
        int capacity) {}
