package com.campus.activities;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class SecurityConfiguration {

    @Bean
    SecurityFilterChain webSecurity(HttpSecurity http) throws Exception {
        return http
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.GET, "/", "/assets/**", "/activities/**", "/registration/**", "/attendance/*")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, "/registration/*", "/attendance/*").permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .anyRequest().denyAll())
                .formLogin(form -> form.loginPage("/login").defaultSuccessUrl("/admin/activities", true).permitAll())
                .logout(logout -> logout.logoutSuccessUrl("/login?logout"))
                .build();
    }

    @Bean
    UserDetailsService activityAdministrators(JdbcClient database) {
        return username -> database.sql("""
                SELECT username, password_digest FROM activity_administrators WHERE username = :username
                """)
                .param("username", username)
                .query((row, number) -> User.withUsername(row.getString("username"))
                        .password(row.getString("password_digest"))
                        .roles("ADMIN")
                        .build())
                .optional()
                .orElseThrow(() -> new UsernameNotFoundException("Activity administrator not found"));
    }

    @Bean
    PasswordEncoder administratorPasswords() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    ApplicationRunner seedAdministrator(
            JdbcClient database,
            PasswordEncoder passwords,
            @Value("${app.admin.username}") String username,
            @Value("${app.admin.password}") String password) {
        return args -> {
            boolean administratorExists = database.sql("SELECT EXISTS (SELECT 1 FROM activity_administrators)")
                    .query(Boolean.class).single();
            if (administratorExists) {
                return;
            }
            if (username.isBlank() || username.length() > 80) {
                throw new IllegalStateException("ACTIVITY_ADMIN_USERNAME must contain between 1 and 80 characters.");
            }
            int passwordBytes = password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
            if (password.length() < 10 || passwordBytes > 72) {
                throw new IllegalStateException(
                        "Set ACTIVITY_ADMIN_PASSWORD to at least 10 characters and at most 72 UTF-8 bytes before first start.");
            }
            database.sql("""
                    INSERT INTO activity_administrators (username, password_digest) VALUES (:username, :password)
                    """)
                    .param("username", username)
                    .param("password", passwords.encode(password))
                    .update();
        };
    }
}
