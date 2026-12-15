package com.campus.activities.settings;

import java.net.URI;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.stereotype.Service;

@Service
@DependsOnDatabaseInitialization
class PublicAddressService {

    private final PublicAddressRepository addresses;
    private final String initialAddress;
    private final ConnectivityCheck check;

    PublicAddressService(PublicAddressRepository addresses, ConnectivityCheck check,
            @Value("${app.public-base-url}") String initialAddress) {
        this.addresses = addresses;
        this.check = check;
        this.initialAddress = initialAddress.strip();
    }

    @PostConstruct
    void initialize() {
        if (!addresses.initialized()) {
            addresses.initialize(initialAddress.isEmpty() ? null : origin(initialAddress));
        }
    }

    void specify(String input, URI browser) {
        String value = input.strip();
        if (value.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) {
            value = browser.getScheme() + "://" + value + (browser.getPort() == -1 ? "" : ":" + browser.getPort());
        }
        addresses.save(origin(value));
        check.invalidate();
    }

    void follow() {
        addresses.save(null);
        check.invalidate();
    }

    private static URI origin(String value) {
        URI uri = URI.create(value);
        if (value.length() > 512 || uri.getHost() == null
                || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                || !uri.getRawPath().matches("/?") || uri.getAuthority().endsWith(":")
                || uri.getPort() == 0 || uri.getPort() > 65535) {
            throw new IllegalArgumentException("Expected an HTTP(S) origin");
        }
        return URI.create(uri.getScheme() + "://" + uri.getRawAuthority());
    }
}
