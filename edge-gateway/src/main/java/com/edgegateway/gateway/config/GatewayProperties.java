package com.edgegateway.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Gateway Configuration Properties
 */
@Configuration
@ConfigurationProperties(prefix = "gateway")
public class GatewayProperties {

    private Backend backend = new Backend();
    private RateLimiter rateLimiter = new RateLimiter();
    private Cache cache = new Cache();

    public Backend getBackend() { return backend; }
    public void setBackend(Backend backend) { this.backend = backend; }
    public RateLimiter getRateLimiter() { return rateLimiter; }
    public void setRateLimiter(RateLimiter rateLimiter) { this.rateLimiter = rateLimiter; }
    public Cache getCache() { return cache; }
    public void setCache(Cache cache) { this.cache = cache; }

    /**
     * Backend service configuration
     */
    public static class Backend {
        private String baseUrl = "http://localhost:8081";
        private String pathPrefix = "/api";

        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public String getPathPrefix() { return pathPrefix; }
        public void setPathPrefix(String pathPrefix) { this.pathPrefix = pathPrefix; }
    }

    /**
     * Rate limiter configuration (Token Bucket)
     */
    public static class RateLimiter {
        private boolean enabled = true;
        private int capacity = 10;           // Max tokens in bucket
        private double refillRate = 1.0;     // Tokens per second
        private int maxBuckets = 100000;     // Max IPs to track (prevent OOM)
        private int cleanupIntervalSeconds = 60; // How often to clean old buckets

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public int getCapacity() { return capacity; }
        public void setCapacity(int capacity) { this.capacity = capacity; }
        public double getRefillRate() { return refillRate; }
        public void setRefillRate(double refillRate) { this.refillRate = refillRate; }
        public int getMaxBuckets() { return maxBuckets; }
        public void setMaxBuckets(int maxBuckets) { this.maxBuckets = maxBuckets; }
        public int getCleanupIntervalSeconds() { return cleanupIntervalSeconds; }
        public void setCleanupIntervalSeconds(int cleanupIntervalSeconds) { 
            this.cleanupIntervalSeconds = cleanupIntervalSeconds; 
        }
    }

    /**
     * Cache configuration
     */
    public static class Cache {
        private boolean enabled = true;
        private int maxSize = 10000;         // Max cached items
        private int ttlSeconds = 10;         // Time to live
        private int initialCapacity = 1000;  // Initial hash table size

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public int getMaxSize() { return maxSize; }
        public void setMaxSize(int maxSize) { this.maxSize = maxSize; }
        public int getTtlSeconds() { return ttlSeconds; }
        public void setTtlSeconds(int ttlSeconds) { this.ttlSeconds = ttlSeconds; }
        public int getInitialCapacity() { return initialCapacity; }
        public void setInitialCapacity(int initialCapacity) { this.initialCapacity = initialCapacity; }
    }
}
