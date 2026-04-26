package com.edgegateway.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Edge Gateway Application
 * 
 * Ultra High Performance Non-Blocking Edge API Gateway.
 * Built on Spring WebFlux with Netty for zero-blocking I/O.
 * 
 * Core Philosophy: "Zero Blocking, Zero Latency"
 * 
 * Features:
 * - Non-blocking reverse proxy with WebClient
 * - Token Bucket rate limiting (per IP)
 * - Caffeine in-memory caching for GET requests
 * - Prometheus metrics for observability
 * 
 * Runs on port 8080.
 */
@SpringBootApplication
public class EdgeGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(EdgeGatewayApplication.class, args);
    }
}
