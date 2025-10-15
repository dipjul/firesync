package com.firesync.utils;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Utility class for implementing retry logic with exponential backoff.
 */
public class RetryUtil {
    private static final Logger logger = LoggerFactory.getLogger(RetryUtil.class);

    /**
     * Execute an operation with retry logic and exponential backoff.
     *
     * @param operation The operation to execute
     * @param maxRetries Maximum number of retry attempts
     * @param initialDelay Initial delay between retries in seconds
     * @param <T> Return type of the operation
     * @return Result of the operation
     * @throws RuntimeException if all retry attempts fail
     */
    public static <T> T executeWithRetry(Supplier<T> operation, int maxRetries, int initialDelay) {
        Exception lastException = null;
        
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                if (attempt > 0) {
                    long delay = calculateDelay(attempt, initialDelay);
                    logger.info("Retry attempt {} after {} seconds", attempt, delay);
                    Thread.sleep(delay * 1000);
                }
                
                return operation.get();
                
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Operation interrupted", e);
            } catch (Exception e) {
                lastException = e;
                logger.warn("Attempt {} failed: {}", attempt + 1, e.getMessage());
                
                if (attempt == maxRetries) {
                    logger.error("All {} retry attempts failed", maxRetries + 1);
                    break;
                }
            }
        }
        
        throw new RuntimeException("Operation failed after " + (maxRetries + 1) + " attempts", lastException);
    }

    /**
     * Execute an operation with retry logic and exponential backoff (void version).
     *
     * @param operation The operation to execute
     * @param maxRetries Maximum number of retry attempts
     * @param initialDelay Initial delay between retries in seconds
     * @throws RuntimeException if all retry attempts fail
     */
    public static void executeWithRetry(Runnable operation, int maxRetries, int initialDelay) {
        executeWithRetry(() -> {
            operation.run();
            return null;
        }, maxRetries, initialDelay);
    }

    /**
     * Calculate exponential backoff delay.
     *
     * @param attempt Current attempt number (1-based)
     * @param initialDelay Initial delay in seconds
     * @return Delay in seconds
     */
    private static long calculateDelay(int attempt, int initialDelay) {
        // Exponential backoff: initialDelay * (2 ^ (attempt - 1))
        // Cap at 60 seconds to avoid excessive delays
        long delay = (long) (initialDelay * Math.pow(2, attempt - 1));
        return Math.min(delay, 60);
    }

    /**
     * Check if an exception is retryable.
     *
     * @param exception The exception to check
     * @return true if the exception is retryable, false otherwise
     */
    public static boolean isRetryableException(Exception exception) {
        if (exception == null) {
            return false;
        }

        String message = exception.getMessage();
        if (message == null) {
            return false;
        }

        // Network-related errors
        if (message.contains("Connection") || 
            message.contains("timeout") || 
            message.contains("network") ||
            message.contains("SocketTimeoutException") ||
            message.contains("ConnectException")) {
            return true;
        }

        // HTTP 5xx errors (server errors)
        if (message.contains("500") || 
            message.contains("502") || 
            message.contains("503") || 
            message.contains("504")) {
            return true;
        }

        // Rate limiting (429)
        if (message.contains("429") || message.contains("rate limit")) {
            return true;
        }

        return false;
    }
}
