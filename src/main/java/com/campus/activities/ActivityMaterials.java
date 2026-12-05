package com.campus.activities;

import java.io.IOException;
import java.net.URI;

import org.springframework.validation.BindingResult;
import org.springframework.web.multipart.MultipartFile;

record ActivityMaterials(String submittedLiveUrl, Attachment replacement, boolean removeAttachment) {

    private static final long MAX_ATTACHMENT_BYTES = 5L * 1024 * 1024;

    static ActivityMaterials read(ActivityForm form, BindingResult errors) {
        String liveUrl = form.liveUrl() == null ? null : form.liveUrl().strip();
        if (liveUrl != null && !liveUrl.isEmpty() && !isWebLink(liveUrl)) {
            errors.rejectValue("liveUrl", "invalidLiveUrl", "请输入完整的 HTTP 或 HTTPS 直播链接");
        }
        boolean remove = Boolean.TRUE.equals(form.removeAttachment());
        Attachment replacement = readAttachment(form.attachment(), remove, errors);
        return new ActivityMaterials(liveUrl, replacement, remove);
    }

    boolean changesAttachment() {
        return replacement != null || removeAttachment;
    }

    String liveUrlToStore() {
        return submittedLiveUrl == null || submittedLiveUrl.isEmpty() ? null : submittedLiveUrl;
    }

    private static boolean isWebLink(String value) {
        try {
            URI url = URI.create(value);
            return ("http".equalsIgnoreCase(url.getScheme()) || "https".equalsIgnoreCase(url.getScheme()))
                    && url.getHost() != null && url.getUserInfo() == null
                    && (url.getPort() == -1 || (url.getPort() >= 1 && url.getPort() <= 65535));
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private static Attachment readAttachment(MultipartFile file, boolean remove, BindingResult errors) {
        if (file == null || (file.isEmpty() && (file.getOriginalFilename() == null || file.getOriginalFilename().isBlank()))) {
            return null;
        }
        if (remove) {
            errors.rejectValue("attachment", "conflictingAttachmentChange", "请在替换附件与移除附件中选择一项");
            return null;
        }
        if (file.isEmpty() || file.getSize() > MAX_ATTACHMENT_BYTES) {
            errors.rejectValue("attachment", "unsupportedAttachmentSize", "请选择大于 0 且不超过 5 MB 的附件");
            return null;
        }

        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).strip();
        if (name.isEmpty() || name.equals(".") || name.equals("..") || name.length() > 255
                || name.chars().anyMatch(Character::isISOControl)) {
            errors.rejectValue("attachment", "invalidAttachmentName", "附件文件名无效或超过 255 个字符");
            return null;
        }
        if (errors.hasErrors()) {
            return null;
        }
        try {
            return new Attachment(name, file.getBytes());
        } catch (IOException unreadable) {
            errors.rejectValue("attachment", "unreadableAttachment", "未能读取附件，请重新选择文件");
            return null;
        }
    }

    record Attachment(String name, byte[] content) {}
}
