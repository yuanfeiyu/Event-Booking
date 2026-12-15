package com.campus.activities.activity;

import java.time.LocalDateTime;
import java.util.Base64;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class ActivityFormController {

    private static final String FORM_VIEW = "admin/activity-form";

    private final ActivityRepository activities;
    private final ActivityManagementService management;

    ActivityFormController(ActivityRepository activities, ActivityManagementService management) {
        this.activities = activities;
        this.management = management;
    }

    @GetMapping("/admin/activities/new")
    String newActivity(Model model) {
        model.addAttribute("form", ActivityForm.empty());
        model.addAttribute("types", activities.types());
        return FORM_VIEW;
    }

    @GetMapping("/admin/activities/{id}/preview")
    String previewSaved(@PathVariable long id, Model model) {
        var activity = requireNonDeletedActivity(id);
        model.addAttribute("activity", activity);
        model.addAttribute("savedId", id);
        return "admin/preview";
    }

    @PostMapping("/admin/activities/preview")
    String preview(@Valid @ModelAttribute("form") ActivityForm form, BindingResult errors,
            @RequestParam(required = false) Long editingId, Model model) {
        var previous = editingId == null ? null : requireNonDeletedActivity(editingId);
        var types = activities.types();
        var materials = ActivityFormValidator.validateAndReadMaterials(form, types, errors);
        if (previous != null && !errors.hasErrors()) {
            if (form.capacity() < previous.registrationCount()) {
                capacityError(errors, previous.registrationCount());
            }
            var existing = new ActivitySchedule(previous.startsAt(), previous.endsAt(), previous.registrationDeadline());
            if (!existing.equals(form.schedule()) && activities.hasAttendance(previous.id())) {
                scheduleError(errors);
            }
        }
        if (errors.hasErrors()) {
            model.addAttribute("types", types);
            return previous == null ? FORM_VIEW : editPage(previous, form, types, model);
        }
        String type = types.stream().filter(t -> t.id() == form.typeId()).findFirst().orElseThrow().name();
        String file = materials.replacement() != null ? materials.replacement().name()
                : previous == null || materials.removeAttachment() ? null : previous.attachmentName();
        var cover = materials.cover();
        if (cover != null) {
            model.addAttribute("inlineCover", "data:" + cover.type() + ";base64,"
                    + Base64.getEncoder().encodeToString(cover.content()));
        }
        model.addAttribute("savedId", editingId);
        model.addAttribute("activity", new Preview(form.title(), form.typeId(), type, form.description(), form.venue(),
                form.startsAt(), form.endsAt(), form.registrationDeadline(), form.capacity(), materials.liveUrlToStore(),
                file, previous == null ? 0 : previous.registrationCount(),
                previous != null && previous.hasCover() && !materials.removeCover()));
        return "admin/preview";
    }

    record Preview(String title, long typeId, String typeName, String description, String venue,
            LocalDateTime startsAt, LocalDateTime endsAt, LocalDateTime registrationDeadline,
            int capacity, String liveUrl, String attachmentName, long registrationCount, boolean hasCover) {}

    @PostMapping("/admin/activities")
    String create(
            @Valid @ModelAttribute("form") ActivityForm form,
            BindingResult errors,
            Model model,
            RedirectAttributes redirect) {
        var types = activities.types();
        var materials = ActivityFormValidator.validateAndReadMaterials(form, types, errors);
        if (errors.hasErrors()) {
            model.addAttribute("types", types);
            return FORM_VIEW;
        }
        management.createDraft(form.details(), materials);
        redirect.addFlashAttribute("notice", "活动草稿已保存。");
        return "redirect:/admin/activities";
    }

    @GetMapping("/admin/activities/{id}/edit")
    String editActivity(@PathVariable long id, Model model) {
        Activity activity = requireNonDeletedActivity(id);
        var form = ActivityForm.from(activity);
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
        var materials = ActivityFormValidator.validateAndReadMaterials(form, types, errors);
        if (!errors.hasErrors()) {
            var result = management.update(id, form.details(), materials);
            switch (result.status()) {
                case UPDATED -> {
                    redirect.addFlashAttribute("notice", "活动修改已保存。");
                    return "redirect:/admin/activities/" + id;
                }
                case MISSING -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
                case SCHEDULE_LOCKED -> scheduleError(errors);
                case CAPACITY_TOO_LOW -> capacityError(errors, result.registrationCount());
            }
        }
        return editPage(requireNonDeletedActivity(id), form, types, model);
    }

    private static void capacityError(BindingResult errors, long count) {
        errors.rejectValue("capacity", "capacityBelowRegistrationCount",
                "已成功报名 %d 人，人数上限不能低于 %d。".formatted(count, count));
    }

    private static void scheduleError(BindingResult errors) {
        errors.reject("scheduleLocked", "活动已有签到记录，不能调整举办时间或报名截止时间。另办场次请创建新活动。");
    }

    private String editPage(
            Activity activity, ActivityForm form, List<ActivityRepository.ActivityType> types, Model model) {
        model.addAttribute("editingActivity", activity);
        model.addAttribute("types", types);
        model.addAttribute("scheduleLocked", activities.hasAttendance(activity.id()));
        model.addAttribute("textTimeInput", form.needsTextTimeInput());
        return FORM_VIEW;
    }

    private Activity requireNonDeletedActivity(long id) {
        return activities.findActive(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
