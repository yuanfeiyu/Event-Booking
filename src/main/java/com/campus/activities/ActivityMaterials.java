package com.campus.activities;

import java.io.IOException;
import java.net.IDN;
import java.net.URI;

import org.springframework.validation.BindingResult;
import org.springframework.web.multipart.MultipartFile;

record ActivityMaterials(String submittedLiveUrl, Attachment replacement, boolean removeAttachment) {

    private static final long MAX_ATTACHMENT_BYTES = 5L * 1024 * 1024;

    static ActivityMaterials read(ActivityForm form, BindingResult errors) {
        String liveUrl = form.liveUrl() == null ? null : form.liveUrl().strip();
        if (liveUrl != null && !liveUrl.isEmpty() && !errors.hasFieldErrors("liveUrl") && !isWebLink(liveUrl)) {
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
            String scheme = url.getScheme();
            if (!("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    || url.getRawAuthority() == null) {
                return false;
            }
            URI authority = url.getHost() == null ? parseInternationalAuthority(url) : url;
            int port = authority.getPort();
            return authority.getHost() != null && authority.getRawUserInfo() == null
                    && (port == -1 || (port >= 1 && port <= 65535));
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private static URI parseInternationalAuthority(URI url) {
        String authority = url.getRawAuthority();
        int portSeparator = authority.lastIndexOf(':');
        String host = portSeparator < 0 ? authority : authority.substring(0, portSeparator);
        String port = portSeparator < 0 ? "" : authority.substring(portSeparator);
        // Convert only for validation. Leave the submitted hostname for the browser to resolve.
        return URI.create(url.getScheme() + "://" + IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES) + port);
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
