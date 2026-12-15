package com.campus.activities.registration;

import java.time.Clock;
import java.util.Optional;

import com.campus.activities.CampusTime;
import com.campus.activities.MainlandMobile;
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
class RegistrationController {

    private final ActivityAccess activities;
    private final RegistrationRepository registrations;
    private final RegistrationService service;
    private final Clock clock;

    RegistrationController(
            ActivityAccess activities, RegistrationRepository registrations, RegistrationService service, Clock clock) {
        this.activities = activities;
        this.registrations = registrations;
        this.service = service;
        this.clock = clock;
    }

    @GetMapping("/registration/{publicId}")
    String registration(@PathVariable String publicId, Model model) {
        model.addAttribute("registration", new RegistrationForm(null, null, null));
        return registrationPage(activities.findPublished(publicId), model);
    }

    @PostMapping("/registration/{publicId}")
    String submit(
            @PathVariable String publicId,
            @Valid @ModelAttribute("registration") RegistrationForm form,
            BindingResult errors,
            Model model) {
        if (!errors.hasErrors()) {
            switch (service.register(publicId, form.submission())) {
                case REGISTERED -> {
                    model.addAttribute("activity", activities.findPublishedForReceipt(publicId)
                            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
                    String mobile = form.mobile();
                    model.addAttribute("maskedMobile", MainlandMobile.mask(mobile));
                    return "public/receipt";
                }
                case ALREADY_REGISTERED -> model.addAttribute("registrationNotice", "该手机号已报名，无需重复提交。");
                case FULL -> model.addAttribute("registrationProblem", "本场活动已满员。");
                case CLOSED -> { /* The page distinguishes the deadline from the end of the activity. */ }
                case UNKNOWN_COLLEGE -> errors.rejectValue("collegeId", "unknownCollege", "请选择有效的学院");
                case UNAVAILABLE -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            }
        }
        return registrationPage(activities.findPublished(publicId), model);
    }

    private String registrationPage(Optional<Activity> published, Model model) {
        Activity activity = published.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Activity.Status status = activity.statusAt(CampusTime.now(clock));
        boolean full = activity.registrationCount() >= activity.capacity();
        boolean showForm = status == Activity.Status.OPEN && !full && !model.containsAttribute("registrationNotice");

        model.addAttribute("activity", activity);
        model.addAttribute("status", status);
        model.addAttribute("full", full);
        model.addAttribute("showForm", showForm);
        if (showForm) {
            model.addAttribute("colleges", registrations.colleges());
        }
        return "public/registration";
    }
}
