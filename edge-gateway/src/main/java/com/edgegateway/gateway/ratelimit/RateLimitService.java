package com.edgegateway.gateway.ratelimit;

import com.edgegateway.gateway.config.GatewayProperties;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.concurrent.*;

/**
 * Rate Limit Service
 * 
 * Manages per-IP rate limiting using Token Bucket algorithm.
 * 
 * Key Features:
 * - Lock-free ConcurrentHashMap for bucket storage
 * - Lazy token refill (calculated on access)
 * - Automatic cleanup of stale buckets (prevents OOM)
 * - Maximum bucket count enforcement
 * 
 * Thread Safety: All operations are non-blocking and thread-safe.
 */
@Service
public class RateLimitService {

    private static final Logger log = LoggerFactory.getLogger(RateLimitService.class);

    private final GatewayProperties.RateLimiter config;
    private final ConcurrentHashMap<String, TokenBucket> buckets;
    private final ScheduledExecutorService cleanupExecutor;

    private final ConcurrentHashMap<String, Long> lastAccessTime;

    public RateLimitService(GatewayProperties properties) {
        this.config = properties.getRateLimiter();
        this.buckets = new ConcurrentHashMap<>(1024);
        this.lastAccessTime = new ConcurrentHashMap<>(1024);
        this.cleanupExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "rate-limit-cleanup");
            t.setDaemon(true);
            return t;
        });
    }

    @PostConstruct
    public void init() {
        if (config.isEnabled()) {
            cleanupExecutor.scheduleAtFixedRate(
                    this::cleanupStaleBuckets,
                    config.getCleanupIntervalSeconds(),
                    config.getCleanupIntervalSeconds(),
                    TimeUnit.SECONDS
            );
            log.info("Rate limiter initialized: capacity={}, refillRate={}/sec, maxBuckets={}",
                    config.getCapacity(), config.getRefillRate(), config.getMaxBuckets());
        } else {
            log.info("Rate limiter is DISABLED");
        }
    }

    @PreDestroy
    public void shutdown() {
        cleanupExecutor.shutdown();
        try {
            if (!cleanupExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                cleanupExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            cleanupExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Try to acquire a token for the given client IP.
     * 
     * @param clientIp The client's IP address
     * @return Mono<Boolean> - true if allowed, false if rate limited
     */
    public Mono<Boolean> tryAcquire(String clientIp) {
        if (!config.isEnabled()) {
            return Mono.just(true);
        }

        if (buckets.size() >= config.getMaxBuckets() && !buckets.containsKey(clientIp)) {
            log.warn("Rate limiter bucket limit reached ({}), rejecting new IP: {}", 
                    config.getMaxBuckets(), clientIp);
            return Mono.just(false);
        }

        TokenBucket bucket = buckets.computeIfAbsent(clientIp, 
                k -> new TokenBucket(config.getCapacity(), config.getRefillRate()));

        lastAccessTime.put(clientIp, System.nanoTime());

        boolean allowed = bucket.tryAcquire();
        
        return Mono.just(allowed);
    }

    /**
     * Get the refill rate (for Retry-After header calculation).
     */
    public double getRefillRate() {
        return config.getRefillRate();
    }

    /**
     * Get current number of tracked IPs (for metrics).
     */
    public int getActiveBuckets() {
        return buckets.size();
    }

    /**
     * Cleanup stale buckets that haven't been accessed recently.
     * 
     * This prevents unbounded memory growth from tracking too many IPs.
     * A bucket is considered stale if not accessed for 2x cleanup interval.
     */
    private void cleanupStaleBuckets() {
        long now = System.nanoTime();
        long staleThresholdNanos = config.getCleanupIntervalSeconds() * 2L * 1_000_000_000L;
        int removed = 0;

        for (Map.Entry<String, Long> entry : lastAccessTime.entrySet()) {
            String ip = entry.getKey();
            long lastAccess = entry.getValue();
            
            if (now - lastAccess > staleThresholdNanos) {
                buckets.remove(ip);
                lastAccessTime.remove(ip);
                removed++;
            }
        }

        if (removed > 0) {
            log.info("Cleaned up {} stale rate limit buckets, {} remaining", removed, buckets.size());
        }
    }

    /**
     * Get bucket info for a specific IP (for monitoring/debugging).
     */
    public Map<String, Object> getBucketInfo(String clientIp) {
        TokenBucket bucket = buckets.get(clientIp);
        if (bucket == null) {
            return Map.of("exists", false);
        }
        return Map.of(
                "exists", true,
                "tokens", bucket.getTokenCount(),
                "capacity", config.getCapacity(),
                "refillRate", config.getRefillRate()
        );
    }

    /**
     * Clear all buckets (for testing).
     */
    public void clearAll() {
        buckets.clear();
        lastAccessTime.clear();
    }
}
