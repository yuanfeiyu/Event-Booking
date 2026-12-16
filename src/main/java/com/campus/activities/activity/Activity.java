package com.campus.activities.activity;

import java.time.LocalDateTime;

public record Activity(
        long id,
        String publicId,
        long typeId,
        String typeName,
        String title,
        String description,
        String venue,
        LocalDateTime startsAt,
        LocalDateTime endsAt,
        LocalDateTime registrationDeadline,
        int capacity,
        long registrationCount,
        LocalDateTime publishedAt,
        boolean deleted,
        String liveUrl,
        String attachmentName,
        boolean hasCover) {

    public Status statusAt(LocalDateTime time) {
        if (publishedAt == null) {
            return Status.DRAFT;
        }
        if (!time.isBefore(endsAt)) {
            return Status.ENDED;
        }
        return time.isBefore(registrationDeadline) ? Status.OPEN : Status.CLOSED;
    }

    boolean canPublishAt(LocalDateTime time) {
        return publishedAt == null && time.isBefore(registrationDeadline);
    }

    public boolean availableForAttendanceManagement() {
        return publishedAt != null && !deleted;
    }

    boolean canSharePosterAt(LocalDateTime time) {
        return !deleted && publishedAt != null && time.isBefore(endsAt);
    }

    public enum Status {
        DRAFT("未发布"),
        OPEN("报名中"),
        CLOSED("已截止"),
        ENDED("已结束");

        private final String label;

        Status(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }
}
