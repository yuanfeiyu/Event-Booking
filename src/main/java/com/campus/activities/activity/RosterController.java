package com.campus.activities.activity;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

@Controller
class RosterController {
    private final ActivityRosterQuery roster;
    private final ActivityRepository activities;

    RosterController(ActivityRosterQuery roster, ActivityRepository activities) {
        this.roster = roster;
        this.activities = activities;
    }

    @GetMapping("/admin/registrations")
    String registrations(@ModelAttribute("filter") RosterFilter filter, BindingResult errors, Model model) {
        model.addAttribute("activeSection", "registrations");
        model.addAttribute("colleges", roster.colleges());
        if (filter.activityId() != null) {
            model.addAttribute("activity", activities.findActive(filter.activityId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        }
        if (errors.hasErrors() || filter.reversed()) {
            model.addAttribute("error", filter.reversed() ? "结束日期不能早于开始日期" : "请检查查询条件");
        } else {
            model.addAttribute("roster", roster.search(filter));
        }
        return "admin/registrations";
    }

    @GetMapping("/admin/activities/{id}/attendance")
    String attendance(@PathVariable long id, @RequestParam(required = false) Boolean attended,
            @RequestParam(defaultValue = "1") int page, Model model) {
        var activity = activities.findActive(id).filter(Activity::availableForAttendanceManagement)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var result = roster.search(RosterFilter.forActivity(id, attended, page));
        model.addAttribute("activeSection", "attendance");
        model.addAttribute("activity", activity);
        model.addAttribute("roster", result);
        model.addAttribute("attended", attended);
        return "admin/attendance";
    }

    @GetMapping("/admin/registrations/{id}/mobile")
    ResponseEntity<String> mobile(@PathVariable long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(roster.mobile(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
    }
}
