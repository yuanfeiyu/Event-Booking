package com.campus.activities.settings;

import java.net.URI;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Service
@DependsOnDatabaseInitialization
public class PublicAddressService {

    private final PublicAddressRepository addresses;
    private final String initialAddress;

    PublicAddressService(PublicAddressRepository addresses, @Value("${app.public-base-url}") String initialAddress) {
        this.addresses = addresses;
        this.initialAddress = initialAddress.strip();
    }

    @PostConstruct
    void initialize() {
        if (!addresses.initialized()) {
            addresses.initialize(initialAddress.isEmpty() ? null : origin(initialAddress));
        }
    }

    public PublicAddress current() {
        return new PublicAddress(browserAddress(), addresses.fixedOrigin());
    }

    void specify(String input) {
        String value = input.strip();
        if (value.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) {
            URI browser = browserAddress();
            value = browser.getScheme() + "://" + value + (browser.getPort() == -1 ? "" : ":" + browser.getPort());
        }
        addresses.save(origin(value));
    }

    void follow() {
        addresses.save(null);
    }

    private static URI browserAddress() {
        return ServletUriComponentsBuilder.fromCurrentContextPath().build().toUri();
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
