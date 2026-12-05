package com.campus.activities;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.time.Clock;
import java.util.Map;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageConfig;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.web.util.UriComponentsBuilder;

@Controller
class PublicActivityController {

    private final ActivityRepository activities;
    private final Clock clock;
    private final URI publicOrigin;

    PublicActivityController(
            ActivityRepository activities,
            Clock clock,
            @Value("${app.public-base-url}") String publicBaseUrl) {
        this.activities = activities;
        this.clock = clock;
        this.publicOrigin = publicBaseUrl.isBlank() ? null : URI.create(publicBaseUrl);
        if (publicOrigin != null && (publicOrigin.getHost() == null
                || !("http".equalsIgnoreCase(publicOrigin.getScheme())
                || "https".equalsIgnoreCase(publicOrigin.getScheme()))
                || publicOrigin.getUserInfo() != null || publicOrigin.getQuery() != null
                || publicOrigin.getFragment() != null || !publicOrigin.getPath().matches("/?"))) {
            throw new IllegalArgumentException("ACTIVITY_PUBLIC_BASE_URL must be an HTTP(S) origin, including any port.");
        }
    }

    @GetMapping("/activities/{publicId}")
    String poster(@PathVariable String publicId, Model model) {
        loadActivity(publicId, model);
        return "public/poster";
    }

    @GetMapping("/registration/{publicId}")
    String registration(@PathVariable String publicId, Model model) {
        loadActivity(publicId, model);
        return "public/registration";
    }

    @GetMapping(value = "/activities/{publicId}/registration-qr.png", produces = MediaType.IMAGE_PNG_VALUE)
    ResponseEntity<byte[]> registrationQr(@PathVariable String publicId) throws IOException, WriterException {
        Activity activity = findPublished(publicId);
        var destination = publicOrigin == null
                ? ServletUriComponentsBuilder.fromCurrentContextPath()
                : UriComponentsBuilder.fromUri(publicOrigin);
        String registrationUrl = destination.pathSegment("registration", activity.publicId()).build().toUriString();
        var matrix = new QRCodeWriter().encode(registrationUrl, BarcodeFormat.QR_CODE, 320, 320,
                Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M));
        var image = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", image, new MatrixToImageConfig(0xff17352b, 0xffffffff));
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.noStore())
                .body(image.toByteArray());
    }

    private void loadActivity(String publicId, Model model) {
        Activity activity = findPublished(publicId);
        model.addAttribute("activity", activity);
        model.addAttribute("status", activity.statusAt(ActivityAdminController.campusTime(clock)));
    }

    private Activity findPublished(String publicId) {
        return activities.findPublished(publicId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
