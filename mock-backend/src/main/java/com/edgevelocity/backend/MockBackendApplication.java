package com.edgevelocity.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Mock Backend Application
 * 
 * Simulates a legacy monolith backend service.
 * This service is intentionally blocking (Spring MVC) to represent
 * a typical backend that the Edge Gateway will proxy to.
 * 
 * Runs on port 8081.
 */
@SpringBootApplication
public class MockBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(MockBackendApplication.class, args);
    }
}
