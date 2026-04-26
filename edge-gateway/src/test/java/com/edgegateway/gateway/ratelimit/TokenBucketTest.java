package com.edgegateway.gateway.ratelimit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for Token Bucket rate limiter
 */
class TokenBucketTest {

    @Test
    void testInitialTokens() {
        TokenBucket bucket = new TokenBucket(10, 1.0);
        assertEquals(10, bucket.getTokenCount());
    }

    @Test
    void testAcquireTokens() {
        TokenBucket bucket = new TokenBucket(10, 1.0);
        
        for (int i = 0; i < 10; i++) {
            assertTrue(bucket.tryAcquire(), "Token " + (i + 1) + " should be available");
        }
        
        assertFalse(bucket.tryAcquire(), "Bucket should be empty");
    }

    @Test
    void testRefill() throws InterruptedException {
        TokenBucket bucket = new TokenBucket(5, 10.0); // 10 tokens/sec = 1 every 100ms
        
        for (int i = 0; i < 5; i++) {
            bucket.tryAcquire();
        }
        assertEquals(0, bucket.getTokenCount());
        
        Thread.sleep(250);
        
        assertTrue(bucket.tryAcquire());
    }

    @Test
    void testCapacityLimit() throws InterruptedException {
        TokenBucket bucket = new TokenBucket(5, 100.0); // Fast refill
        
        for (int i = 0; i < 5; i++) {
            bucket.tryAcquire();
        }
        
        Thread.sleep(200);
        
        assertTrue(bucket.getTokenCount() <= 5);
    }

    @Test
    void testConcurrentAccess() throws InterruptedException {
        TokenBucket bucket = new TokenBucket(100, 0); // No refill
        
        Thread[] threads = new Thread[10];
        int[] acquired = new int[10];
        
        for (int i = 0; i < 10; i++) {
            final int threadIdx = i;
            threads[i] = new Thread(() -> {
                for (int j = 0; j < 20; j++) {
                    if (bucket.tryAcquire()) {
                        acquired[threadIdx]++;
                    }
                }
            });
        }
        
        for (Thread t : threads) t.start();
        for (Thread t : threads) t.join();
        
        int total = 0;
        for (int a : acquired) total += a;
        
        assertEquals(100, total, "Exactly 100 tokens should have been acquired");
    }
}
