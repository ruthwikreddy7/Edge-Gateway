package com.edgegateway.gateway.controller;

import com.edgegateway.gateway.cache.CacheService;
import com.edgegateway.gateway.metrics.GatewayMetrics;
import com.edgegateway.gateway.ratelimit.RateLimitService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Admin Controller
 * 
 * Provides administrative endpoints for monitoring and debugging.
 * These endpoints bypass the proxy and respond directly.
 */
@RestController
@RequestMapping("/admin")
public class AdminController {

    private final CacheService cacheService;
    private final RateLimitService rateLimitService;
    private final GatewayMetrics metrics;

    public AdminController(
            CacheService cacheService,
            RateLimitService rateLimitService,
            GatewayMetrics metrics) {
        this.cacheService = cacheService;
        this.rateLimitService = rateLimitService;
        this.metrics = metrics;
    }

    /**
     * Get gateway status overview.
     */
    @GetMapping("/status")
    public Mono<Map<String, Object>> getStatus() {
        Map<String, Object> status = new LinkedHashMap<>();
        
        status.put("gateway", "edge-velocity");
        status.put("status", "UP");
        status.put("timestamp", System.currentTimeMillis());
        
        Map<String, Object> metricsInfo = new LinkedHashMap<>();
        metricsInfo.put("totalRequests", metrics.getTotalRequests());
        metricsInfo.put("cacheHits", metrics.getCacheHits());
        metricsInfo.put("cacheMisses", metrics.getCacheMisses());
        metricsInfo.put("rateLimitRejections", metrics.getRateLimitRejections());
        status.put("metrics", metricsInfo);
        
        status.put("cache", cacheService.getCacheInfo());
        
        Map<String, Object> rateLimitInfo = new LinkedHashMap<>();
        rateLimitInfo.put("activeBuckets", rateLimitService.getActiveBuckets());
        rateLimitInfo.put("refillRate", rateLimitService.getRefillRate());
        status.put("rateLimiter", rateLimitInfo);
        
        return Mono.just(status);
    }

    /**
     * Get rate limit bucket info for a specific IP.
     */
    @GetMapping("/ratelimit/bucket")
    public Mono<Map<String, Object>> getBucketInfo(@RequestParam String ip) {
        return Mono.just(rateLimitService.getBucketInfo(ip));
    }

    /**
     * Clear all cached responses.
     */
    @GetMapping("/cache/clear")
    public Mono<Map<String, Object>> clearCache() {
        cacheService.invalidateAll();
        return Mono.just(Map.of(
            "action", "cache_cleared",
            "timestamp", System.currentTimeMillis()
        ));
    }

    /**
     * Clear all rate limit buckets.
     */
    @GetMapping("/ratelimit/clear")
    public Mono<Map<String, Object>> clearRateLimits() {
        rateLimitService.clearAll();
        return Mono.just(Map.of(
            "action", "rate_limits_cleared",
            "timestamp", System.currentTimeMillis()
        ));
    }
}
