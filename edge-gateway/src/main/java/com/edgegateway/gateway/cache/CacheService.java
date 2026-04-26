package com.edgegateway.gateway.cache;

import java.time.Duration;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.edgegateway.gateway.config.GatewayProperties;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.RemovalCause;
import com.github.benmanes.caffeine.cache.stats.CacheStats;

import jakarta.annotation.PostConstruct;
import reactor.core.publisher.Mono;

/**
 * Response Cache Service using Caffeine.
 */
@Service
public class CacheService {

    private static final Logger log = LoggerFactory.getLogger(CacheService.class);

    private final GatewayProperties.Cache config;
    private Cache<String, CachedResponse> cache;

    /**
     * Cached response holder.
     * Stores the response body and content type for reconstruction.
     */
    public record CachedResponse(
            byte[] body,
            String contentType,
            long cachedAtMillis
    ) {}

    public CacheService(GatewayProperties properties) {
        this.config = properties.getCache();
    }

    @PostConstruct
    public void init() {
        if (config.isEnabled()) {
            this.cache = Caffeine.newBuilder()
                    .maximumSize(config.getMaxSize())
                    .expireAfterWrite(Duration.ofSeconds(config.getTtlSeconds()))
                    .initialCapacity(config.getInitialCapacity())
                    .recordStats() // statistics for metrics
                    .removalListener((String key, CachedResponse value, RemovalCause cause) -> {
                        if (cause != RemovalCause.REPLACED) {
                            log.debug("Cache eviction: key={}, cause={}", key, cause);
                        }
                    })
                    .build();
            
            log.info("Response cache initialized: maxSize={}, ttl={}s", 
                    config.getMaxSize(), config.getTtlSeconds());
        } else {
            log.info("Response cache is DISABLED");
        }
    }

    /**
     * Get cached response for the given key.
     * 
     * @param cacheKey The cache key (path-queryString)
     * @return Mono<CachedResponse> - empty if not found
     */
    public Mono<CachedResponse> get(String cacheKey) {
        if (!config.isEnabled() || cache == null) {
            return Mono.empty();
        }

        CachedResponse cached = cache.getIfPresent(cacheKey);
        if (cached != null) {
            return Mono.just(cached);
        }
        return Mono.empty();
    }

    /**
     * Store response in cache.
     */
    public Mono<Void> put(String cacheKey, byte[] body, String contentType) {
        if (!config.isEnabled() || cache == null) {
            return Mono.empty();
        }

        if (body.length > 1024 * 1024) {
            log.debug("Skipping cache for large response: {} bytes", body.length);
            return Mono.empty();
        }

        CachedResponse cached = new CachedResponse(
                body,
                contentType,
                System.currentTimeMillis()
        );
        
        cache.put(cacheKey, cached);
        log.debug("Cached response: key={}, size={} bytes", cacheKey, body.length);
        
        return Mono.empty();
    }

    /**
     * Invalidate a specific cache entry.
     */
    public void invalidate(String cacheKey) {
        if (cache != null) {
            cache.invalidate(cacheKey);
        }
    }

    /**
     * Clear all cached entries.
     */
    public void invalidateAll() {
        if (cache != null) {
            cache.invalidateAll();
            log.info("Cache invalidated");
        }
    }

    /**
     * Get cache statistics for metrics.
     */
    public CacheStats getStats() {
        if (cache == null) {
            return CacheStats.empty();
        }
        return cache.stats();
    }

    /**
     * Get current cache size.
     */
    public long getSize() {
        if (cache == null) {
            return 0;
        }
        return cache.estimatedSize();
    }

    /**
     * Get cache info for monitoring.
     */
    public Map<String, Object> getCacheInfo() {
        if (!config.isEnabled() || cache == null) {
            return Map.of("enabled", false);
        }

        CacheStats stats = cache.stats();
        return Map.of(
                "enabled", true,
                "size", cache.estimatedSize(),
                "maxSize", config.getMaxSize(),
                "ttlSeconds", config.getTtlSeconds(),
                "hitCount", stats.hitCount(),
                "missCount", stats.missCount(),
                "hitRate", stats.hitRate(),
                "evictionCount", stats.evictionCount()
        );
    }

    /**
     * Cache enable check
     */
    public boolean isEnabled() {
        return config.isEnabled() && cache != null;
    }
}
