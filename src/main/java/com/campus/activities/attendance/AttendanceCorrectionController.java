package com.campus.activities.attendance;

import java.security.Principal;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/activities/{activity}/attendance/registrations/{id}")
class AttendanceCorrectionController {
    private final AttendanceCorrections corrections;

    AttendanceCorrectionController(AttendanceCorrections corrections) {
        this.corrections = corrections;
    }

    @GetMapping
    List<AttendanceCorrections.Event> history(@PathVariable long activity, @PathVariable long id) {
        return corrections.history(activity, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void correct(@PathVariable long activity, @PathVariable long id, @RequestParam long revision,
                 @RequestParam String action, @RequestParam String reason, Principal admin,
                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                 LocalDateTime arrival) {
        corrections.correct(activity, id, revision, action, arrival, reason, admin.getName());
    }
}
