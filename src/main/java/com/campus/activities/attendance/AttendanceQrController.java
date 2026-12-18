package com.campus.activities.attendance;

import java.io.IOException;

import com.campus.activities.ActivityQrCodes;
import com.campus.activities.settings.PublicAddress;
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

    private final AttendanceScreenQuery query;
    private final AttendanceTokens tokens;
    private final PublicAddress address;
    private final ActivityQrCodes qrCodes;

    AttendanceQrController(AttendanceScreenQuery query, AttendanceTokens tokens,
            PublicAddress address, ActivityQrCodes qrCodes) {
        this.query = query;
        this.tokens = tokens;
        this.address = address;
        this.qrCodes = qrCodes;
    }

    @GetMapping(value = "/admin/activities/{id}/attendance-qr.png", produces = MediaType.IMAGE_PNG_VALUE)
    ResponseEntity<byte[]> attendanceQr(@PathVariable long id) throws IOException, WriterException {
        var result = query.read(id).filter(s -> s.window() == AttendanceWindow.OPEN)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return qrCodes.image(address.link("attendance", result.publicId())
                + "?token=" + tokens.sign(result.publicId(), result.instant()));
    }
}
