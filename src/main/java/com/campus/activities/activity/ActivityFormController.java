package com.campus.activities.activity;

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

    @PostMapping("/admin/activities")
    String create(
            @Valid @ModelAttribute("form") ActivityForm form,
            BindingResult errors,
            Model model,
            RedirectAttributes redirect) {
        var types = activities.types();
        ActivityFormValidator.validateSchedule(form.schedule(), errors);
        ActivityFormValidator.validateType(form.typeId(), types, errors);
        var materials = ActivityMaterialForm.read(form, errors);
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
        ActivityFormValidator.validateSchedule(form.schedule(), errors);
        ActivityFormValidator.validateType(form.typeId(), types, errors);
        var materials = ActivityMaterialForm.read(form, errors);
        if (!errors.hasErrors()) {
            var result = management.update(id, form.details(), materials);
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
        return FORM_VIEW;
    }

    private Activity requireNonDeletedActivity(long id) {
        return activities.findActive(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
