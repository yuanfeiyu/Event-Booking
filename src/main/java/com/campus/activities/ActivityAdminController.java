package com.campus.activities;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class ActivityAdminController {

    private static final String REDIRECT_TO_LIST = "redirect:/admin/activities";

    private final ActivityRepository activities;
    private final Clock clock;

    ActivityAdminController(ActivityRepository activities, Clock clock) {
        this.activities = activities;
        this.clock = clock;
    }

    @GetMapping("/")
    String home() {
        return REDIRECT_TO_LIST;
    }

    @GetMapping("/login")
    String login() {
        return "login";
    }

    @GetMapping("/admin/activities")
    String list(Model model) {
        List<Activity> saved = activities.list();
        LocalDateTime now = campusTime(clock);
        model.addAttribute("items", saved.stream()
                .map(activity -> new ListItem(activity, activity.statusAt(now), activity.canPublishAt(now)))
                .toList());
        return "admin/activities";
    }

    @GetMapping("/admin/activities/new")
    String newActivity(Model model) {
        model.addAttribute("form", new ActivityForm(null, null, null, null, null, null, null, null));
        model.addAttribute("types", activities.types());
        return "admin/new-activity";
    }

    @PostMapping("/admin/activities")
    String create(
            @Valid @ModelAttribute("form") ActivityForm form,
            BindingResult errors,
            Model model,
            RedirectAttributes redirect) {
        var types = activities.types();
        if (form.typeId() != null && types.stream().noneMatch(type -> type.id() == form.typeId())) {
            errors.rejectValue("typeId", "unknownType", "请选择有效的活动类型");
        }
        if (form.startsAt() != null && form.endsAt() != null && !form.startsAt().isBefore(form.endsAt())) {
            errors.rejectValue("endsAt", "invalidOrder", "结束时间必须晚于开始时间");
        }
        if (form.startsAt() != null && form.registrationDeadline() != null
                && form.registrationDeadline().isAfter(form.startsAt())) {
            errors.rejectValue("registrationDeadline", "invalidDeadline", "报名截止时间不得晚于活动开始时间");
        }
        if (errors.hasErrors()) {
            model.addAttribute("types", types);
            return "admin/new-activity";
        }
        activities.create(form);
        redirect.addFlashAttribute("notice", "活动已保存，可以发布。");
        return REDIRECT_TO_LIST;
    }

    @PostMapping("/admin/activities/{id}/publish")
    String publish(@PathVariable long id, RedirectAttributes redirect) {
        if (activities.publish(id, campusTime(clock))) {
            redirect.addFlashAttribute("notice", "活动已发布。");
        } else {
            Activity activity = activities.find(id)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
            if (activity.publishedAt() == null) {
                redirect.addFlashAttribute("error", "报名截止时间已到，无法发布。");
            } else {
                redirect.addFlashAttribute("notice", "活动已经发布。");
            }
        }
        return REDIRECT_TO_LIST;
    }

    static LocalDateTime campusTime(Clock clock) {
        return LocalDateTime.ofInstant(clock.instant(), CampusActivitiesApplication.CAMPUS_ZONE)
                .truncatedTo(ChronoUnit.MICROS);
    }

    record ListItem(Activity activity, Activity.Status status, boolean canPublish) {}
}
