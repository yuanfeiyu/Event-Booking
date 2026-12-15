package com.campus.activities.activity;

import java.net.IDN;
import java.net.URI;

record ActivityMaterials(String submittedLiveUrl, Attachment replacement, boolean removeAttachment,
        Cover cover, boolean removeCover) {

    boolean changesCover() {
        return cover != null || removeCover;
    }

    record Cover(String type, byte[] content) {}

    boolean changesAttachment() {
        return replacement != null || removeAttachment;
    }

    String liveUrlToStore() {
        return submittedLiveUrl == null || submittedLiveUrl.isEmpty() ? null : submittedLiveUrl;
    }

    static boolean isWebLink(String value) {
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

    record Attachment(String name, byte[] content) {}
}
