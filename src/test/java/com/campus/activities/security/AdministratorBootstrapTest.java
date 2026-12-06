package com.campus.activities.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class AdministratorBootstrapTest {

    private final ActivityAdministratorRepository administrators = mock(ActivityAdministratorRepository.class);
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();

    @Test
    void dockerDemoCanSeedAdminWithTheDefaultPassword() {
        bootstrap("docker-demo", "admin", "admin").run(new DefaultApplicationArguments());

        var digest = ArgumentCaptor.forClass(String.class);
        verify(administrators).create(eq("admin"), digest.capture());
        assertThat(passwords.matches("admin", digest.getValue())).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
        "default, admin, admin",
        "docker-demo, operator, admin",
        "docker-demo, admin, weak"
    })
    void otherConfigurationsStillRejectShortPasswords(String profile, String username, String password) {
        assertThatThrownBy(() -> bootstrap(profile, username, password).run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ACTIVITY_ADMIN_PASSWORD");
        verify(administrators, never()).create(anyString(), anyString());
    }

    private AdministratorBootstrap bootstrap(String profile, String username, String password) {
        var environment = new MockEnvironment();
        environment.setActiveProfiles(profile);
        return new AdministratorBootstrap(administrators, passwords, username, password, environment);
    }
}
