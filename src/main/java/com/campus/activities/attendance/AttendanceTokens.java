package com.campus.activities.attendance;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class AttendanceTokens {
    private final SecretKeySpec key;

    AttendanceTokens(@Value("${ACTIVITY_ATTENDANCE_SIGNING_KEY:}") String configured) {
        byte[] secret = configured.getBytes(StandardCharsets.UTF_8);
        if (configured.isBlank()) {
            secret = new byte[32];
            new SecureRandom().nextBytes(secret);
        } else if (secret.length < 32) {
            throw new IllegalArgumentException("ACTIVITY_ATTENDANCE_SIGNING_KEY 至少需要 32 字节");
        }
        key = new SecretKeySpec(secret, "HmacSHA256");
    }

    static long remaining(Instant at) {
        return 30000 - Math.floorMod(at.toEpochMilli(), 30000);
    }

    public String sign(String publicId, Instant at) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            String message = publicId + ":" + Math.floorDiv(at.getEpochSecond(), 30);
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
    }

    boolean valid(String id, String token, Instant at) {
        return token != null && token.length() == 43 && MessageDigest.isEqual(
                sign(id, at).getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8));
    }
}
