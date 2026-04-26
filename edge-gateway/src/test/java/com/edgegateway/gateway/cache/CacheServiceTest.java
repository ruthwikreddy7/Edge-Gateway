package com.edgegateway.gateway.cache;

import com.edgegateway.gateway.config.GatewayProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for Response Cache Service
 */
class CacheServiceTest {

    private CacheService cacheService;

    @BeforeEach
    void setUp() {
        GatewayProperties properties = new GatewayProperties();
        properties.getCache().setEnabled(true);
        properties.getCache().setMaxSize(100);
        properties.getCache().setTtlSeconds(1); // 1 second TTL for testing
        properties.getCache().setInitialCapacity(10);
        
        cacheService = new CacheService(properties);
        cacheService.init();
    }

    @Test
    void testCachePutAndGet() {
        String key = "/api/data-id=1";
        byte[] body = "{\"payload\":\"test\"}".getBytes(StandardCharsets.UTF_8);
        String contentType = "application/json";
        
        StepVerifier.create(cacheService.put(key, body, contentType))
                .verifyComplete();
        
        StepVerifier.create(cacheService.get(key))
                .assertNext(cached -> {
                    assertArrayEquals(body, cached.body());
                    assertEquals(contentType, cached.contentType());
                })
                .verifyComplete();
    }

    @Test
    void testCacheMiss() {
        StepVerifier.create(cacheService.get("/non-existent-key"))
                .verifyComplete(); // Should be empty
    }

    @Test
    void testCacheExpiration() throws InterruptedException {
        String key = "/api/expiring";
        byte[] body = "temporary".getBytes(StandardCharsets.UTF_8);
        
        cacheService.put(key, body, "text/plain").block();
        
        assertNotNull(cacheService.get(key).block());
        
        Thread.sleep(1500);
        
        assertNull(cacheService.get(key).block());
    }

    @Test
    void testCacheInvalidation() {
        String key = "/api/invalidate";
        byte[] body = "data".getBytes(StandardCharsets.UTF_8);
        
        cacheService.put(key, body, "text/plain").block();
        assertNotNull(cacheService.get(key).block());
        
        cacheService.invalidate(key);
        
        assertNull(cacheService.get(key).block());
    }

    @Test
    void testCacheStats() {
        cacheService.put("/key1", "data1".getBytes(), "text/plain").block();
        cacheService.get("/key1").block(); // Hit
        cacheService.get("/key2").block(); // Miss
        
        var info = cacheService.getCacheInfo();
        assertTrue((Boolean) info.get("enabled"));
        assertTrue((Long) info.get("size") >= 1);
    }

    @Test
    void testLargeResponseNotCached() {
        byte[] largeBody = new byte[2 * 1024 * 1024];
        
        cacheService.put("/large", largeBody, "application/octet-stream").block();
        
        assertNull(cacheService.get("/large").block());
    }
}
