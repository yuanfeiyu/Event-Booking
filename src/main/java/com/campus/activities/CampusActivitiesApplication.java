package com.campus.activities;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class CampusActivitiesApplication {

    public static final ZoneId CAMPUS_ZONE = ZoneId.of("Asia/Shanghai");

    public static void main(String[] args) {
        SpringApplication.run(CampusActivitiesApplication.class, args);
    }

    static LocalDateTime campusTime(Clock clock) {
        return LocalDateTime.ofInstant(clock.instant(), CampusActivitiesApplication.CAMPUS_ZONE)
                .truncatedTo(ChronoUnit.MICROS);
    }

    @Bean
    Clock campusClock() {
        return Clock.system(CAMPUS_ZONE);
    }
}
