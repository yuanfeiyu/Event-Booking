package com.campus.activities.attendance;

import java.io.IOException;

import com.campus.activities.ActivityQrCodes;
import com.campus.activities.activity.ActivityAccess;
import com.google.zxing.WriterException;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

@Controller
class AttendanceQrController {

    private final ActivityAccess activities;
    private final ActivityQrCodes qrCodes;

    AttendanceQrController(ActivityAccess activities, ActivityQrCodes qrCodes) {
        this.activities = activities;
        this.qrCodes = qrCodes;
    }

    @GetMapping(value = "/admin/activities/{id}/attendance-qr.png", produces = MediaType.IMAGE_PNG_VALUE)
    ResponseEntity<byte[]> attendanceQr(@PathVariable long id) throws IOException, WriterException {
        String publicId = activities.findPublishedPublicId(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return qrCodes.image("attendance", publicId);
    }
}
