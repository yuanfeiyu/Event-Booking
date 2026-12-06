package com.campus.activities;

import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Profile("docker-demo")
@RestController
class DockerReadinessController {

    private final ApplicationAvailability availability;

    DockerReadinessController(ApplicationAvailability availability) {
        this.availability = availability;
    }

    @GetMapping("/readyz")
    ResponseEntity<Void> readiness() {
        HttpStatus status = availability.getReadinessState() == ReadinessState.ACCEPTING_TRAFFIC
                ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(status).build();
    }
}
