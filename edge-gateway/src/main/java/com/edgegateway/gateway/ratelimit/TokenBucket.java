package com.edgegateway.gateway.ratelimit;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Token Bucket implementation for rate limiting.
 * 
 * Uses lazy refill strategy for efficiency:
 * - Tokens are only calculated when accessed
 * - Uses AtomicLong for thread-safe, lock-free operations
 * - No synchronized blocks (performance critical)
 * 
 * Thread Safety: Achieved through CAS operations on atomic variables.
 */
public class TokenBucket {

    private final int capacity;
    private final double refillRate; // tokens per second
    
    private final AtomicLong tokens;
    private final AtomicLong lastRefillTimeNanos;

    /**
     * Create a new token bucket.
     * 
     * @param capacity Maximum tokens the bucket can hold
     * @param refillRate Tokens added per second
     */
    public TokenBucket(int capacity, double refillRate) {
        this.capacity = capacity;
        this.refillRate = refillRate;
        this.tokens = new AtomicLong(capacity); // Start full
        this.lastRefillTimeNanos = new AtomicLong(System.nanoTime());
    }

    /**
     * Try to acquire a token from the bucket.
     * 
     * Algorithm:
     * 1. Calculate tokens to add based on time elapsed
     * 2. Refill bucket (capped at capacity)
     * 3. Try to consume a token
     * 
     * @return true if token was acquired, false if bucket is empty
     */
    public boolean tryAcquire() {
        long now = System.nanoTime();
        
        while (true) {
            long lastRefill = lastRefillTimeNanos.get();
            long currentTokens = tokens.get();
            
            long elapsedNanos = now - lastRefill;
            double elapsedSeconds = elapsedNanos / 1_000_000_000.0;
            long tokensToAdd = (long) (elapsedSeconds * refillRate);
            
            long newTokens = Math.min(capacity, currentTokens + tokensToAdd);
            
            if (tokensToAdd > 0) {
                if (!lastRefillTimeNanos.compareAndSet(lastRefill, now)) {
                    continue;
                }
                tokens.set(newTokens);
            }
            
            long current = tokens.get();
            if (current <= 0) {
                return false;
            }
            
            if (tokens.compareAndSet(current, current - 1)) {
                return true;
            }
        }
    }

    /**
     * Get current token count (for monitoring).
     */
    public long getTokenCount() {
        return tokens.get();
    }

    /**
     * Get time of last access (for cleanup).
     */
    public long getLastAccessTimeNanos() {
        return lastRefillTimeNanos.get();
    }

    /**
     * Reset bucket to full capacity (for testing).
     */
    public void reset() {
        tokens.set(capacity);
        lastRefillTimeNanos.set(System.nanoTime());
    }
}
