package com.campus.activities.activity;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;

import com.campus.activities.ActivityQrCodes;
import com.campus.activities.CampusTime;
import com.campus.activities.settings.PublicAddressService;
import com.google.zxing.WriterException;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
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
    private final PublicAddressService addresses;

    PublicActivityController(ActivityRepository activities, Clock clock, ActivityQrCodes qrCodes,
            PublicAddressService addresses) {
        this.activities = activities;
        this.clock = clock;
        this.qrCodes = qrCodes;
        this.addresses = addresses;
    }

    @GetMapping("/activities/{publicId}")
    String poster(@PathVariable String publicId, Model model) {
        Activity activity = findPublished(publicId);
        model.addAttribute("activity", activity);
        model.addAttribute("status", activity.statusAt(CampusTime.now(clock)));
        model.addAttribute("localOnly", addresses.current().localOnly());
        return "public/poster";
    }

    @GetMapping(value = "/activities/{publicId}/registration-qr.png", produces = MediaType.IMAGE_PNG_VALUE)
    ResponseEntity<byte[]> registrationQr(@PathVariable String publicId) throws IOException, WriterException {
        return qrCodes.image("registration", findPublished(publicId).publicId());
    }

    @GetMapping("/activities/{publicId}/attachment")
    ResponseEntity<byte[]> attachment(@PathVariable String publicId) {
        var attachment = activities.findPublishedAttachment(publicId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String disposition = ContentDisposition.attachment().filename(attachment.name(), StandardCharsets.UTF_8)
                .build().toString();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .body(attachment.content());
    }

    private Activity findPublished(String publicId) {
        return activities.findPublished(publicId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
