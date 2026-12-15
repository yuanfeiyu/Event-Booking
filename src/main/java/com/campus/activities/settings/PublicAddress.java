package com.campus.activities.settings;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;

import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.RequestScope;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.web.util.UriComponentsBuilder;

@Component
@RequestScope
public class PublicAddress {

    private final URI browser;
    private final URI fixed;

    PublicAddress(PublicAddressRepository addresses) {
        this.browser = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUri();
        this.fixed = addresses.fixedOrigin();
    }

    public URI browser() {
        return browser;
    }

    public URI fixed() {
        return fixed;
    }

    public URI effective() {
        return fixed == null ? browser : fixed;
    }

    public String link(String route, String publicId) {
        return UriComponentsBuilder.fromUri(effective()).pathSegment(route, publicId).build().toUriString();
    }

    public boolean localOnly() {
        String host = effective().getHost();
        if (host == null) {
            return false;
        }
        host = host.toLowerCase(Locale.ROOT).replaceFirst("\\.$", "");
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
