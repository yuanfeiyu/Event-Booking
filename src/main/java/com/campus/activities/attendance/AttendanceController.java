package com.campus.activities.attendance;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;

import com.campus.activities.CampusTime;
import com.campus.activities.activity.Activity;
import com.campus.activities.activity.ActivityAccess;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.server.ResponseStatusException;

@Controller
class AttendanceController {

    private final ActivityAccess activities;
    private final AttendanceService attendance;
    private final Clock clock;
    private final AttendanceTokens tokens;

    AttendanceController(ActivityAccess activities, AttendanceService attendance, Clock clock, AttendanceTokens tokens) {
        this.tokens = tokens;
        this.activities = activities;
        this.attendance = attendance;
        this.clock = clock;
    }

    @GetMapping("/attendance/{publicId}")
    String attendance(@PathVariable String publicId, @RequestParam(required = false) String token, Model model) {
        model.addAttribute("attendance", new AttendanceForm(null));
        return attendancePage(activities.findPublished(publicId), token, model);
    }

    @PostMapping("/attendance/{publicId}")
    String submit(
            @PathVariable String publicId,
            @Valid @ModelAttribute("attendance") AttendanceForm form,
            BindingResult errors,
            @RequestParam(required = false) String token, @RequestAttribute Instant receivedAt,
            Model model) {
        if (!tokens.valid(publicId, token, receivedAt)) {
            return attendancePage(activities.findPublished(publicId), null, model);
        }
        if (!errors.hasErrors()) {
            var result = attendance.checkIn(publicId, form.mobile());
            switch (result.outcome()) {
                case CHECKED_IN -> {
                    model.addAttribute("activity", activities.findPublishedForReceipt(publicId)
                            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
                    model.addAttribute("checkedInAt", result.checkedInAt());
                    return "public/receipt";
                }
                case ALREADY_CHECKED_IN -> model.addAttribute("attendanceNotice", "该手机号已签到，无需重复提交。");
                case NOT_STARTED -> model.addAttribute("attendanceProblem", "签到未开始。");
                case ENDED -> model.addAttribute("attendanceProblem", "签到已结束。");
                case NOT_REGISTERED -> errors.rejectValue("mobile", "notRegistered", "该手机号未在本场活动报名");
                case UNAVAILABLE -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            }
        }
        return attendancePage(activities.findPublished(publicId), token, model);
    }

    private String attendancePage(Optional<Activity> published, String token, Model model) {
        Activity activity = published.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var instant = clock.instant();
        var now = CampusTime.at(instant);
        var status = AttendanceWindow.at(activity.startsAt(), activity.endsAt(), now);

        model.addAttribute("activity", activity);
        model.addAttribute("status", status);
        model.addAttribute("attendanceOpensAt", AttendanceWindow.opensAt(activity.startsAt()));
        boolean valid = tokens.valid(activity.publicId(), token, instant);
        boolean open = status == AttendanceWindow.OPEN && !model.containsAttribute("attendanceNotice");
        if (open && !valid) model.addAttribute("attendanceProblem", "签到二维码已过期或无效，请重新扫描现场二维码。");
        model.addAttribute("showForm", open && valid);
        model.addAttribute("token", token);
        model.addAttribute("remaining", Math.min(AttendanceTokens.remaining(instant),
                java.time.Duration.between(now, activity.endsAt()).toMillis()));
        return "public/attendance";
    }
}
