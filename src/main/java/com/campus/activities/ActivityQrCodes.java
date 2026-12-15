package com.campus.activities;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;

import com.campus.activities.settings.PublicAddressService;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageConfig;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

@Component
public class ActivityQrCodes {

    private final PublicAddressService addresses;

    ActivityQrCodes(PublicAddressService addresses) {
        this.addresses = addresses;
    }

    public ResponseEntity<byte[]> image(String route, String publicId) throws IOException, WriterException {
        String address = addresses.current().link(route, publicId);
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
