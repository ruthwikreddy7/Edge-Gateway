package com.edgegateway.gateway.metrics;

import com.edgegateway.gateway.cache.CacheService;
import com.edgegateway.gateway.ratelimit.RateLimitService;
import io.micrometer.core.instrument.*;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Gateway Metrics
 * 
 * Custom metrics for observability of the Edge Gateway.
 * Exposed via /actuator/prometheus for Grafana dashboards.
 * 
 * Required Metrics:
 * - gateway.requests.total (Tags: status, source={upstream|cache})
 * - gateway.latency (Timer: P50, P95, P99)
 * - ratelimit.rejected.total
 * - cache.hit.rate (Gauge)
 * - cache.size (Gauge)
 * - ratelimit.buckets (Gauge)
 */
@Component
public class GatewayMetrics implements MeterBinder {

    private final CacheService cacheService;
    private final RateLimitService rateLimitService;

    private final AtomicLong totalRequests = new AtomicLong(0);
    private final AtomicLong cacheHits = new AtomicLong(0);
    private final AtomicLong cacheMisses = new AtomicLong(0);
    private final AtomicLong rateLimitRejections = new AtomicLong(0);

    private Counter requestsTotal;
    private Counter cacheHitsCounter;
    private Counter cacheMissesCounter;
    private Counter rateLimitRejectionsCounter;
    private Timer gatewayLatencyTimer;
    private MeterRegistry registry;

    public GatewayMetrics(CacheService cacheService, RateLimitService rateLimitService) {
        this.cacheService = cacheService;
        this.rateLimitService = rateLimitService;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        this.registry = registry;

        this.requestsTotal = Counter.builder("gateway.requests.total")
                .description("Total number of requests processed by the gateway")
                .register(registry);

        this.cacheHitsCounter = Counter.builder("gateway.cache.hits")
                .description("Number of cache hits")
                .tag("result", "hit")
                .register(registry);

        this.cacheMissesCounter = Counter.builder("gateway.cache.misses")
                .description("Number of cache misses")
                .tag("result", "miss")
                .register(registry);

        this.rateLimitRejectionsCounter = Counter.builder("ratelimit.rejected.total")
                .description("Total number of requests rejected by rate limiter")
                .register(registry);

        this.gatewayLatencyTimer = Timer.builder("gateway.latency")
                .description("Gateway request latency")
                .publishPercentiles(0.5, 0.95, 0.99)
                .publishPercentileHistogram()
                .register(registry);

        Gauge.builder("gateway.cache.size", cacheService, CacheService::getSize)
                .description("Current number of items in cache")
                .register(registry);

        Gauge.builder("gateway.cache.hit.rate", this, metrics -> {
            long hits = metrics.cacheHits.get();
            long total = hits + metrics.cacheMisses.get();
            return total > 0 ? (double) hits / total : 0.0;
        })
                .description("Cache hit rate (0.0 - 1.0)")
                .register(registry);

        Gauge.builder("ratelimit.buckets.active", rateLimitService, RateLimitService::getActiveBuckets)
                .description("Number of active rate limit buckets (tracked IPs)")
                .register(registry);
    }

    /**
     * Record a cache hit.
     */
    public void recordCacheHit(long startTimeNanos) {
        totalRequests.incrementAndGet();
        cacheHits.incrementAndGet();
        
        if (cacheHitsCounter != null) {
            cacheHitsCounter.increment();
        }
        if (requestsTotal != null) {
            requestsTotal.increment();
        }
        
        recordLatency(startTimeNanos);
    }

    /**
     * Record an upstream (backend) request.
     */
    public void recordUpstreamRequest(long startTimeNanos, int statusCode) {
        totalRequests.incrementAndGet();
        cacheMisses.incrementAndGet();
        
        if (cacheMissesCounter != null) {
            cacheMissesCounter.increment();
        }
        if (requestsTotal != null) {
            requestsTotal.increment();
        }
        
        if (registry != null) {
            Counter.builder("gateway.upstream.requests")
                    .tag("status", String.valueOf(statusCode))
                    .tag("status_class", getStatusClass(statusCode))
                    .register(registry)
                    .increment();
        }
        
        recordLatency(startTimeNanos);
    }

    /**
     * Record a rate limit rejection.
     */
    public void recordRateLimitRejection() {
        rateLimitRejections.incrementAndGet();
        
        if (rateLimitRejectionsCounter != null) {
            rateLimitRejectionsCounter.increment();
        }
    }

    /**
     * Record request latency.
     */
    private void recordLatency(long startTimeNanos) {
        if (gatewayLatencyTimer != null) {
            long durationNanos = System.nanoTime() - startTimeNanos;
            gatewayLatencyTimer.record(durationNanos, TimeUnit.NANOSECONDS);
        }
    }

    /**
     * Get HTTP status class (2xx, 3xx, 4xx, 5xx).
     */
    private String getStatusClass(int statusCode) {
        if (statusCode >= 200 && statusCode < 300) return "2xx";
        if (statusCode >= 300 && statusCode < 400) return "3xx";
        if (statusCode >= 400 && statusCode < 500) return "4xx";
        if (statusCode >= 500) return "5xx";
        return "unknown";
    }

    public long getTotalRequests() { return totalRequests.get(); }
    public long getCacheHits() { return cacheHits.get(); }
    public long getCacheMisses() { return cacheMisses.get(); }
    public long getRateLimitRejections() { return rateLimitRejections.get(); }
}
