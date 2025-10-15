package com.firesync;

import com.firesync.utils.RetryUtil;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for RetryUtil.
 */
class RetryUtilTest {
    
    @Test
    void testSuccessfulOperation() {
        AtomicInteger attempts = new AtomicInteger(0);
        
        String result = RetryUtil.executeWithRetry(() -> {
            attempts.incrementAndGet();
            return "success";
        }, 3, 1);
        
        assertEquals("success", result);
        assertEquals(1, attempts.get());
    }
    
    @Test
    void testRetryableOperation() {
        AtomicInteger attempts = new AtomicInteger(0);
        
        String result = RetryUtil.executeWithRetry(() -> {
            int attempt = attempts.incrementAndGet();
            if (attempt < 3) {
                throw new RuntimeException("Connection timeout");
            }
            return "success after retries";
        }, 3, 1);
        
        assertEquals("success after retries", result);
        assertEquals(3, attempts.get());
    }
    
    @Test
    void testMaxRetriesExceeded() {
        AtomicInteger attempts = new AtomicInteger(0);
        
        assertThrows(RuntimeException.class, () -> {
            RetryUtil.executeWithRetry(() -> {
                attempts.incrementAndGet();
                throw new RuntimeException("Persistent failure");
            }, 2, 1);
        });
        
        assertEquals(3, attempts.get()); // Initial attempt + 2 retries
    }
    
    @Test
    void testIsRetryableException() {
        assertTrue(RetryUtil.isRetryableException(new RuntimeException("Connection timeout")));
        assertTrue(RetryUtil.isRetryableException(new RuntimeException("HTTP 500 Internal Server Error")));
        assertTrue(RetryUtil.isRetryableException(new RuntimeException("HTTP 429 rate limit exceeded")));
        assertFalse(RetryUtil.isRetryableException(new RuntimeException("HTTP 404 Not Found")));
        assertFalse(RetryUtil.isRetryableException(new RuntimeException("Authentication failed")));
        assertFalse(RetryUtil.isRetryableException(null));
    }
    
    @Test
    void testVoidOperation() {
        AtomicInteger attempts = new AtomicInteger(0);
        
        RetryUtil.executeWithRetry(() -> {
            attempts.incrementAndGet();
        }, 1, 1);
        
        assertEquals(1, attempts.get());
    }
}
