package com.campus.activities.attendance;

import java.io.IOException;
import java.util.Base64;

import com.campus.activities.ActivityQrCodes;
import com.campus.activities.settings.PublicAddress;
import com.google.zxing.WriterException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;

@Controller
@RequestMapping("/admin/activities/{id}/attendance/screen")
class AttendanceScreenController {
    private final AttendanceScreenQuery query;
    private final ActivityQrCodes codes;
    private final PublicAddress address;
    private final AttendanceTokens tokens;

    AttendanceScreenController(AttendanceScreenQuery query, ActivityQrCodes codes, PublicAddress address, AttendanceTokens tokens) {
        this.tokens = tokens;
        this.query = query;
        this.codes = codes;
        this.address = address;
    }

    @GetMapping
    String screen(@PathVariable long id, Model model) {
        requirePublished(id);
        model.addAttribute("activityId", id);
        return "admin/attendance-screen";
    }

    @GetMapping("/state")
    ResponseEntity<State> state(@PathVariable long id) throws IOException, WriterException {
        var result = requirePublished(id);
        String qr = null;
        if (result.window() == AttendanceWindow.OPEN) {
            qr = Base64.getEncoder().encodeToString(codes.png(address.link("attendance", result.publicId())
                    + "?token=" + tokens.sign(result.publicId(), result.instant())));
        }
        var summary = result.summary();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new State(
                result.title(), result.window(), result.remainingMs(), summary.registered(), summary.attended(),
                summary.absent(), summary.rate(), qr, AttendanceTokens.remaining(result.instant()), address.localOnly()));
    }

    private AttendanceScreenQuery.Snapshot requirePublished(long id) {
        return query.read(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    record State(String title, AttendanceWindow window, long remainingMs, long registered, long attended,
            long absent, String rate, String qr, long refreshMs, boolean localOnly) {}
}
