package com.campus.activities;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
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
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class ActivityQrCodes {

    private final URI publicOrigin;

    ActivityQrCodes(@Value("${app.public-base-url}") String publicBaseUrl) {
        this.publicOrigin = publicBaseUrl.isBlank() ? null : URI.create(publicBaseUrl);
        if (publicOrigin != null && (publicOrigin.getHost() == null
                || !("http".equalsIgnoreCase(publicOrigin.getScheme())
                || "https".equalsIgnoreCase(publicOrigin.getScheme()))
                || publicOrigin.getUserInfo() != null || publicOrigin.getQuery() != null
                || publicOrigin.getFragment() != null || !publicOrigin.getPath().matches("/?"))) {
            throw new IllegalArgumentException("ACTIVITY_PUBLIC_BASE_URL must be an HTTP(S) origin, including any port.");
        }
    }

    public ResponseEntity<byte[]> image(String route, String publicId) throws IOException, WriterException {
        var destination = publicOrigin == null
                ? ServletUriComponentsBuilder.fromCurrentContextPath()
                : UriComponentsBuilder.fromUri(publicOrigin);
        String address = destination.pathSegment(route, publicId).build().toUriString();
        var matrix = new QRCodeWriter().encode(address, BarcodeFormat.QR_CODE, 320, 320,
                Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M));
        var image = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", image, new MatrixToImageConfig(0xff17352b, 0xffffffff));
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.noStore())
                .body(image.toByteArray());
    }
}
