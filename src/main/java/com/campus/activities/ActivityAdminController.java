package com.campus.activities;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import com.google.zxing.WriterException;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
    private static final LocalDateTime FIRST_SUPPORTED_TIME = LocalDateTime.of(1000, 1, 1, 0, 0);
    private static final LocalDateTime LAST_SUPPORTED_TIME = LocalDateTime.of(9999, 12, 31, 23, 59, 59, 499_999_000);

    private final ActivityRepository activities;
    private final ActivityEditingService editing;
    private final RegistrationRepository registrations;
    private final Clock clock;
    private final ActivityQrCodes qrCodes;

    ActivityAdminController(
            ActivityRepository activities, ActivityEditingService editing, RegistrationRepository registrations,
            Clock clock, ActivityQrCodes qrCodes) {
        this.activities = activities;
        this.editing = editing;
        this.registrations = registrations;
        this.clock = clock;
        this.qrCodes = qrCodes;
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
    String list(@ModelAttribute("filter") ActivityListFilter filter, BindingResult errors, Model model) {
        var types = activities.types();
        validateType(filter.typeId(), types, errors);
        if (filter.hasReversedDates()) {
            errors.rejectValue("toDate", "reversedDates", "结束日期不能早于开始日期");
        }

        List<ListItem> items = List.of();
        if (!errors.hasErrors()) {
            LocalDateTime now = CampusActivitiesApplication.campusTime(clock);
            items = activities.list().stream()
                    .map(activity -> new ListItem(activity, activity.statusAt(now), activity.canPublishAt(now)))
                    .filter(item -> filter.matches(item.activity(), item.status()))
                    .toList();
        }

        model.addAttribute("items", items);
        model.addAttribute("types", types);
        model.addAttribute("statuses", Activity.Status.values());
        model.addAttribute("filterInvalid", errors.hasErrors());
        model.addAttribute("filtered", filter.hasCriteria());
        return "admin/activities";
    }

    @GetMapping("/admin/activities/{id}")
    String details(@PathVariable long id, Model model) {
        model.addAttribute("activity", activities.find(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        model.addAttribute("registrations", registrations.list(id));
        return "admin/activity-details";
    }

    @GetMapping("/admin/activities/{id}/delete")
    String confirmDeletion(@PathVariable long id, Model model) {
        model.addAttribute("activity", requireNonDeletedActivity(id));
        return "admin/activity-delete";
    }

    @PostMapping("/admin/activities/{id}/delete")
    String delete(@PathVariable long id) {
        if (!activities.markDeleted(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return "redirect:/admin/activities/" + id;
    }

    @GetMapping(value = "/admin/activities/{id}/attendance-qr.png", produces = MediaType.IMAGE_PNG_VALUE)
    ResponseEntity<byte[]> attendanceQr(@PathVariable long id) throws IOException, WriterException {
        String publicId = activities.findPublishedPublicId(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return qrCodes.image("attendance", publicId);
    }

    @GetMapping("/admin/activities/new")
    String newActivity(Model model) {
        model.addAttribute("form", new ActivityForm(null, null, null, null, null, null, null, null, null, null, null));
        model.addAttribute("types", activities.types());
        return "admin/activity-form";
    }

    @PostMapping("/admin/activities")
    String create(
            @Valid @ModelAttribute("form") ActivityForm form,
            BindingResult errors,
            Model model,
            RedirectAttributes redirect) {
        var types = activities.types();
        validateForm(form, types, errors);
        var materials = ActivityMaterials.read(form, errors);
        if (errors.hasErrors()) {
            model.addAttribute("types", types);
            return "admin/activity-form";
        }
        activities.create(form, materials);
        redirect.addFlashAttribute("notice", "活动草稿已保存。");
        return REDIRECT_TO_LIST;
    }

    @GetMapping("/admin/activities/{id}/edit")
    String editActivity(@PathVariable long id, Model model) {
        Activity activity = requireNonDeletedActivity(id);
        var form = new ActivityForm(
                activity.title(), activity.typeId(), activity.description(), activity.venue(),
                activity.startsAt(), activity.endsAt(), activity.registrationDeadline(), activity.capacity(),
                activity.liveUrl(), null, null);
        model.addAttribute("form", form);
        return editPage(activity, form, activities.types(), model);
    }

    @PostMapping("/admin/activities/{id}/edit")
    String update(
            @PathVariable long id,
            @Valid @ModelAttribute("form") ActivityForm form,
            BindingResult errors,
            Model model,
            RedirectAttributes redirect) {
        var types = activities.types();
        validateForm(form, types, errors);
        var materials = ActivityMaterials.read(form, errors);
        if (!errors.hasErrors()) {
            var result = editing.update(id, form, materials);
            switch (result.status()) {
                case UPDATED -> {
                    redirect.addFlashAttribute("notice", "活动修改已保存。");
                    return "redirect:/admin/activities/" + id;
                }
                case MISSING -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
                case SCHEDULE_LOCKED -> errors.reject(
                        "scheduleLocked", "活动已有签到记录，不能调整举办时间或报名截止时间。另办场次请创建新活动。");
                case CAPACITY_TOO_LOW -> errors.rejectValue(
                        "capacity", "capacityBelowRegistrationCount",
                        "已成功报名 %d 人，人数上限不能低于 %d。".formatted(
                                result.registrationCount(), result.registrationCount()));
            }
        }
        return editPage(requireNonDeletedActivity(id), form, types, model);
    }

    private String editPage(
            Activity activity, ActivityForm form, List<ActivityRepository.ActivityType> types, Model model) {
        model.addAttribute("editingActivity", activity);
        model.addAttribute("types", types);
        model.addAttribute("scheduleLocked", activities.hasAttendance(activity.id()));
        model.addAttribute("textTimeInput", form.needsTextTimeInput());
        return "admin/activity-form";
    }

    private Activity requireNonDeletedActivity(long id) {
        return activities.find(id).filter(activity -> !activity.deleted())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PostMapping("/admin/activities/{id}/publish")
    String publish(@PathVariable long id, RedirectAttributes redirect) {
        if (activities.publish(id, CampusActivitiesApplication.campusTime(clock))) {
            redirect.addFlashAttribute("notice", "活动已发布。");
        } else {
            Activity activity = requireNonDeletedActivity(id);
            if (activity.publishedAt() == null) {
                redirect.addFlashAttribute("error", "报名截止时间已到，无法发布。");
            } else {
                redirect.addFlashAttribute("notice", "活动已经发布。");
            }
        }
        return REDIRECT_TO_LIST;
    }

    private void validateForm(ActivityForm form, List<ActivityRepository.ActivityType> types, BindingResult errors) {
        validateStoredTime(errors, "startsAt", form.startsAt());
        validateStoredTime(errors, "endsAt", form.endsAt());
        validateStoredTime(errors, "registrationDeadline", form.registrationDeadline());
        validateType(form.typeId(), types, errors);
        if (form.startsAt() != null && form.endsAt() != null && !form.startsAt().isBefore(form.endsAt())) {
            errors.rejectValue("endsAt", "invalidOrder", "结束时间必须晚于开始时间");
        }
        if (form.startsAt() != null && form.registrationDeadline() != null
                && form.registrationDeadline().isAfter(form.startsAt())) {
            errors.rejectValue("registrationDeadline", "invalidDeadline", "报名截止时间不得晚于活动开始时间");
        }
    }

    private void validateType(Long typeId, List<ActivityRepository.ActivityType> types, BindingResult errors) {
        if (typeId != null && types.stream().noneMatch(type -> type.id() == typeId)) {
            errors.rejectValue("typeId", "unknownType", "请选择有效的活动类型");
        }
    }

    private void validateStoredTime(BindingResult errors, String field, LocalDateTime time) {
        if (time == null) {
            return;
        }
        if (time.isBefore(FIRST_SUPPORTED_TIME) || time.isAfter(LAST_SUPPORTED_TIME)) {
            errors.rejectValue(field, "unsupportedTime", "请选择 1000 至 9999 年之间的时间");
        } else if (time.getNano() % 1_000 != 0) {
            errors.rejectValue(field, "unsupportedPrecision", "时间最多支持 6 位小数秒");
        }
    }

    record ListItem(Activity activity, Activity.Status status, boolean canPublish) {}
}
