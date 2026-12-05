package com.campus.activities;

import java.io.IOException;
import java.time.Clock;

import com.google.zxing.WriterException;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

@Controller
class PublicActivityController {

    private final ActivityRepository activities;
    private final Clock clock;
    private final ActivityQrCodes qrCodes;

    PublicActivityController(ActivityRepository activities, Clock clock, ActivityQrCodes qrCodes) {
        this.activities = activities;
        this.clock = clock;
        this.qrCodes = qrCodes;
    }

    @GetMapping("/activities/{publicId}")
    String poster(@PathVariable String publicId, Model model) {
        Activity activity = findPublished(publicId);
        model.addAttribute("activity", activity);
        model.addAttribute("status", activity.statusAt(CampusActivitiesApplication.campusTime(clock)));
        return "public/poster";
    }

    @GetMapping(value = "/activities/{publicId}/registration-qr.png", produces = MediaType.IMAGE_PNG_VALUE)
    ResponseEntity<byte[]> registrationQr(@PathVariable String publicId) throws IOException, WriterException {
        return qrCodes.image("registration", findPublished(publicId).publicId());
    }

    private Activity findPublished(String publicId) {
        return activities.findPublished(publicId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
