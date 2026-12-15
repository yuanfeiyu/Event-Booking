package com.campus.activities.activity;

import java.time.Clock;
import java.util.List;

import com.campus.activities.CampusTime;
import com.campus.activities.settings.PublicAddress;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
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

    private final ActivityRepository activities;
    private final ActivityManagementService management;
    private final ActivityRosterQuery roster;
    private final ActivityListQuery activityList;
    private final PublicAddress publicAddress;
    private final Clock clock;

    ActivityAdminController(ActivityRepository activities, ActivityManagementService management,
            ActivityRosterQuery roster, ActivityListQuery activityList, PublicAddress publicAddress, Clock clock) {
        this.activities = activities;
        this.management = management;
        this.roster = roster;
        this.activityList = activityList;
        this.publicAddress = publicAddress;
        this.clock = clock;
    }

    @GetMapping({"/admin/registrations", "/admin/attendance"})
    String chooseActivity(HttpServletRequest request, Model model) {
        boolean attendance = request.getRequestURI().endsWith("/attendance");
        model.addAttribute("activeSection", attendance ? "attendance" : "registrations");
        model.addAttribute("items", activities.list().stream().filter(a -> a.publishedAt() != null).toList());
        return "admin/choose-activity";
    }

    @GetMapping("/admin/activities")
    String list(@ModelAttribute("filter") ActivityListFilter filter, BindingResult errors, Model model) {
        var types = activities.types();
        ActivityFormValidator.validateType(filter.typeId(), types, errors);
        if (!filter.validOrder()) {
            errors.rejectValue("sort", "invalidOrder", "请选择有效的排序字段和方向");
        }
        if (filter.hasReversedDates()) {
            errors.rejectValue("toDate", "reversedDates", "结束日期不能早于开始日期");
        }

        var page = errors.hasErrors() ? new ActivityListQuery.Page(List.of(), 1, 1, 0) : activityList.find(filter);
        model.addAttribute("page", page);
        model.addAttribute("items", page.items());
        model.addAttribute("types", types);
        model.addAttribute("statuses", Activity.Status.values());
        model.addAttribute("filterInvalid", errors.hasErrors());
        model.addAttribute("filtered", filter.hasCriteria());
        return "admin/activities";
    }

    @GetMapping("/admin/activities/{id}")
    String details(@PathVariable long id, Model model) {
        Activity activity = activities.find(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("activity", activity);
        model.addAttribute("canSharePoster", activity.canSharePosterAt(CampusTime.now(clock)));
        var details = roster.read(activity);
        model.addAttribute("registrations", details.entries());
        model.addAttribute("summary", details.summary());
        return "admin/activity-details";
    }

    @GetMapping("/admin/activities/{id}/poster-link")
    ResponseEntity<PosterLink> posterLink(@PathVariable long id) {
        Activity activity = activities.find(id)
                .filter(item -> item.canSharePosterAt(CampusTime.now(clock)))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new PosterLink(publicAddress.link("activities", activity.publicId()), publicAddress.localOnly()));
    }

    record PosterLink(String url, boolean localOnly) {}

    @GetMapping("/admin/activities/{id}/delete")
    String confirmDeletion(@PathVariable long id, Model model) {
        model.addAttribute("activity", activities.findActive(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        return "admin/activity-delete";
    }

    @PostMapping("/admin/activities/{id}/delete")
    String delete(@PathVariable long id) {
        if (!management.delete(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return "redirect:/admin/activities/" + id;
    }

    @PostMapping("/admin/activities/{id}/publish")
    String publish(@PathVariable long id, RedirectAttributes redirect) {
        switch (management.publish(id)) {
            case PUBLISHED -> redirect.addFlashAttribute("notice", "活动已发布。");
            case DEADLINE_PASSED -> redirect.addFlashAttribute("error", "报名截止时间已到，无法发布。");
            case ALREADY_PUBLISHED -> redirect.addFlashAttribute("notice", "活动已经发布。");
            case MISSING -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return REDIRECT_TO_LIST;
    }
}
