package com.campus.activities.activity;

import java.io.IOException;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

import org.springframework.validation.BindingResult;
import org.springframework.web.multipart.MultipartFile;

final class CoverUpload {
    private CoverUpload() {}

    static ActivityMaterials.Cover read(MultipartFile file, boolean remove, BindingResult errors) {
        if (file == null || (file.isEmpty() && (file.getOriginalFilename() == null || file.getOriginalFilename().isBlank()))) {
            return null;
        }
        if (remove) {
            errors.rejectValue("cover", "conflict", "请在更换封面与移除封面中选择一项");
            return null;
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            errors.rejectValue("cover", "oversize", "封面不能超过 5 MB");
            return null;
        }
        try (var input = new MemoryCacheImageInputStream(file.getInputStream())) {
            var readers = ImageIO.getImageReaders(input);
            if (readers.hasNext()) {
                var reader = readers.next();
                try {
                    String type = switch (reader.getFormatName().toLowerCase(Locale.ROOT)) {
                        case "jpeg", "jpg" -> "image/jpeg";
                        case "png" -> "image/png";
                        case "webp" -> "image/webp";
                        default -> null;
                    };
                    if (type != null) {
                        reader.setInput(input, true, true);
                        var params = reader.getDefaultReadParam();
                        params.setSourceSubsampling(Math.max(1, reader.getWidth(0) / 320),
                                Math.max(1, reader.getHeight(0) / 180), 0, 0);
                        reader.read(0, params);
                        return new ActivityMaterials.Cover(type, file.getBytes());
                    }
                } finally {
                    reader.dispose();
                }
            }
        } catch (IOException | RuntimeException invalidImage) {
            // A malformed image can fail either header parsing or pixel decoding.
        }
        errors.rejectValue("cover", "invalidImage", "请选择有效的 JPG、PNG 或 WebP 封面");
        return null;
    }
}
