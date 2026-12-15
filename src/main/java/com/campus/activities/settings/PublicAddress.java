package com.campus.activities.settings;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;

import org.springframework.web.util.UriComponentsBuilder;

public record PublicAddress(URI browser, URI fixed) {

    public URI effective() {
        return fixed == null ? browser : fixed;
    }

    public String link(String route, String publicId) {
        return UriComponentsBuilder.fromUri(effective()).pathSegment(route, publicId).build().toUriString();
    }

    public boolean localOnly() {
        String host = effective().getHost().toLowerCase(Locale.ROOT).replaceFirst("\\.$", "");
        if (host.equals("localhost") || host.endsWith(".localhost")) {
            return true;
        }
        if (!host.startsWith("[") && !host.matches("[0-9.]+")) {
            return false;
        }
        try {
            InetAddress address = InetAddress.getByName(host);
            return address.isLoopbackAddress() || address.isAnyLocalAddress();
        } catch (UnknownHostException ex) {
            return false;
        }
    }
}
