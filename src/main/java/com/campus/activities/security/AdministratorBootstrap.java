package com.campus.activities.security;

import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
class AdministratorBootstrap implements ApplicationRunner {

    private final ActivityAdministratorRepository administrators;
    private final PasswordEncoder passwords;
    private final String username;
    private final String password;
    private final Environment environment;

    AdministratorBootstrap(ActivityAdministratorRepository administrators, PasswordEncoder passwords,
            @Value("${app.admin.username}") String username, @Value("${app.admin.password}") String password,
            Environment environment) {
        this.administrators = administrators;
        this.passwords = passwords;
        this.username = username;
        this.password = password;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (administrators.hasAdministrator()) {
            return;
        }
        if (username.isBlank() || username.length() > 80) {
            throw new IllegalStateException("ACTIVITY_ADMIN_USERNAME must contain between 1 and 80 characters.");
        }
        int passwordBytes = password.getBytes(StandardCharsets.UTF_8).length;
        boolean demoDefault = environment.matchesProfiles("docker-demo")
                && "admin".equals(username) && "admin".equals(password);
        if (!demoDefault && (password.length() < 10 || passwordBytes > 72)) {
            throw new IllegalStateException(
                    "Set ACTIVITY_ADMIN_PASSWORD to at least 10 characters and at most 72 UTF-8 bytes before first start.");
        }

        administrators.create(username, passwords.encode(password));
    }
}
