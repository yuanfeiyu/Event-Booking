package com.campus.activities.activity;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

@Controller
class CoverController {
    private final ActivityRepository activities;

    CoverController(ActivityRepository activities) {
        this.activities = activities;
    }

    @GetMapping("/admin/activities/{id}/cover")
    ResponseEntity<byte[]> preview(@PathVariable long id) {
        return image(activities.findActive(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)), false);
    }

    @GetMapping("/activities/{publicId}/cover")
    ResponseEntity<byte[]> published(@PathVariable String publicId) {
        return image(activities.findPublished(publicId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)), true);
    }

    private ResponseEntity<byte[]> image(Activity activity, boolean publishedOnly) {
        var cover = activities.cover(activity.id(), publishedOnly)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(cover.type()))
                .cacheControl(CacheControl.noStore()).body(cover.content());
    }
}
