package com.edgevelocity.backend.controller;

import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Mock API Controller
 * 
 * Provides deterministic endpoints for testing the Edge Gateway.
 * - /api/data: Immediate response (fast path)
 * - /api/slow: 200ms delayed response (simulates slow backend)
 * - /api/echo: Echoes request parameters (for routing verification)
 */
@RestController
@RequestMapping("/api")
public class MockApiController {

    private static final Logger log = LoggerFactory.getLogger(MockApiController.class);
    
    private final AtomicLong fastRequestCount = new AtomicLong(0);
    private final AtomicLong slowRequestCount = new AtomicLong(0);

    /**
     * Fast endpoint - Immediate response
     * Used to test baseline gateway throughput.
     */
    @GetMapping(value = "/data", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> getData(
            @RequestParam(name = "id", required = false) String id,
            @RequestHeader(name = "X-Request-ID", required = false) String requestId) {
        
        long count = fastRequestCount.incrementAndGet();
        log.debug("Fast request #{} - id={}, requestId={}", count, id, requestId);
        
        return ResponseEntity.ok(Map.of(
            "payload", "fast",
            "requestCount", count,
            "id", id != null ? id : "none",
            "timestamp", System.currentTimeMillis()
        ));
    }

    /**
     * Slow endpoint - 200ms delay
     * Simulates a backend operation that requires time (DB query, external API call).
     * This is where caching provides the most value.
     */
    @GetMapping(value = "/slow", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> getSlowData(
            @RequestParam(name = "id", required = false) String id,
            @RequestHeader(name = "X-Request-ID", required = false) String requestId) {
        
        long count = slowRequestCount.incrementAndGet();
        log.debug("Slow request #{} - id={}, requestId={}", count, id, requestId);
        
        try {
            Thread.sleep(200);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ResponseEntity.internalServerError().build();
        }
        
        return ResponseEntity.ok(Map.of(
            "payload", "slow",
            "requestCount", count,
            "id", id != null ? id : "none",
            "processingTimeMs", 200,
            "timestamp", System.currentTimeMillis()
        ));
    }

    /**
     * Echo endpoint - Returns request details
     * Useful for verifying that the gateway properly forwards headers and params.
     */
    @GetMapping(value = "/echo", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> echo(
            @RequestParam Map<String, String> allParams,
            @RequestHeader Map<String, String> headers) {
        
        return ResponseEntity.ok(Map.of(
            "params", allParams,
            "receivedHeaders", filterSensitiveHeaders(headers),
            "timestamp", System.currentTimeMillis()
        ));
    }

    /**
     * POST endpoint - For testing non-cached requests
     * Cache should NEVER cache POST requests.
     */
    @PostMapping(value = "/submit", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> submit(@RequestBody(required = false) Map<String, Object> body) {
        return ResponseEntity.ok(Map.of(
            "status", "received",
            "body", body != null ? body : Map.of(),
            "timestamp", System.currentTimeMillis()
        ));
    }

    /**
     * Stats endpoint - For monitoring backend directly
     */
    @GetMapping(value = "/stats", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> stats() {
        return ResponseEntity.ok(Map.of(
            "fastRequests", fastRequestCount.get(),
            "slowRequests", slowRequestCount.get(),
            "totalRequests", fastRequestCount.get() + slowRequestCount.get()
        ));
    }

    /**
     * Filter out sensitive headers for echo response
     */
    private Map<String, String> filterSensitiveHeaders(Map<String, String> headers) {
        return headers.entrySet().stream()
            .filter(e -> !e.getKey().equalsIgnoreCase("Authorization"))
            .filter(e -> !e.getKey().equalsIgnoreCase("Cookie"))
            .collect(java.util.stream.Collectors.toMap(
                Map.Entry::getKey,
                Map.Entry::getValue
            ));
    }
}
