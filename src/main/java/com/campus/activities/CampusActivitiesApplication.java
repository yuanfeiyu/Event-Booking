package com.campus.activities;

import java.time.Clock;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class CampusActivitiesApplication {

    public static void main(String[] args) {
        SpringApplication.run(CampusActivitiesApplication.class, args);
    }

    @Bean
    Clock campusClock() {
        return Clock.system(CampusTime.ZONE);
    }
}
