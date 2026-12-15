package com.campus.activities.activity;

import java.time.LocalDateTime;
import java.util.stream.Stream;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.multipart.MultipartFile;

record ActivityForm(
        @NotBlank(message = "请填写活动名称")
        @Size(max = 120, message = "活动名称最多填写 120 个字符")
        String title,
        @NotNull(message = "请选择活动类型")
        Long typeId,
        @NotBlank(message = "请填写活动简介")
        @Size(max = 2000, message = "活动简介最多填写 2000 个字符")
        String description,
        @NotBlank(message = "请填写活动地点")
        @Size(max = 120, message = "活动地点最多填写 120 个字符")
        String venue,
        @NotNull(message = "请填写活动开始时间")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        LocalDateTime startsAt,
        @NotNull(message = "请填写活动结束时间")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        LocalDateTime endsAt,
        @NotNull(message = "请填写报名截止时间")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        LocalDateTime registrationDeadline,
        @NotNull(message = "请填写人数上限")
        @Positive(message = "人数上限必须大于 0")
        Integer capacity,
        @Size(max = 2048, message = "直播链接最多填写 2048 个字符")
        String liveUrl,
        MultipartFile attachment,
        Boolean removeAttachment,
        MultipartFile cover,
        Boolean removeCover) {

    static ActivityForm empty() {
        return new ActivityForm(null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    static ActivityForm from(Activity activity) {
        return new ActivityForm(
                activity.title(), activity.typeId(), activity.description(), activity.venue(),
                activity.startsAt(), activity.endsAt(), activity.registrationDeadline(), activity.capacity(),
                activity.liveUrl(), null, null, null, null);
    }

    ActivitySchedule schedule() {
        return new ActivitySchedule(startsAt, endsAt, registrationDeadline);
    }

    ActivityDetails details() {
        return new ActivityDetails(title.strip(), typeId, description.strip(), venue.strip(), schedule(), capacity);
    }

    boolean needsTextTimeInput() {
        return Stream.of(startsAt, endsAt, registrationDeadline)
                .anyMatch(time -> time != null && time.getNano() % 1_000_000 != 0);
    }
}
