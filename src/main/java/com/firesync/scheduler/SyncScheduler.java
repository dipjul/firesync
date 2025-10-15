package com.firesync.scheduler;

import com.firesync.GitHubFirestoreSync;
import com.firesync.exceptions.SyncException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Properties;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;


public class SyncScheduler {
    private static final Logger logger = LoggerFactory.getLogger(SyncScheduler.class);
    
    private final GitHubFirestoreSync syncAgent;
    private final ScheduledExecutorService scheduler;
    private final int intervalMinutes;
    private final boolean enabled;
    
    public SyncScheduler(GitHubFirestoreSync syncAgent, Properties properties) {
        this.syncAgent = syncAgent;
        this.enabled = Boolean.parseBoolean(properties.getProperty("sync.schedule.enabled", "false"));
        this.intervalMinutes = Integer.parseInt(properties.getProperty("sync.schedule.interval.minutes", "10"));
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "sync-scheduler");
            t.setDaemon(true);
            return t;
        });
        
        logger.info("SyncScheduler initialized: enabled={}, interval={} minutes", enabled, intervalMinutes);
    }
    

    public void start() {
        if (!enabled) {
            logger.info("Scheduler is disabled, running one-time sync");
            runSyncOnce();
            return;
        }
        
        logger.info("Starting scheduler with {} minute interval", intervalMinutes);
        
        // Schedule the sync task
        scheduler.scheduleAtFixedRate(
            this::runSyncTask,
            0, // Initial delay
            intervalMinutes,
            TimeUnit.MINUTES
        );
        
        // Add shutdown hook for graceful termination
        Runtime.getRuntime().addShutdownHook(new Thread(this::shutdown));
    }
    

    private void runSyncOnce() {
        try {
            logger.info("Starting one-time sync");
            syncAgent.runSync();
            logger.info("One-time sync completed successfully");
        } catch (SyncException e) {
            logger.error("One-time sync failed", e);
        }
    }
    

    private void runSyncTask() {
        try {
            logger.info("Starting scheduled sync at {}", java.time.LocalDateTime.now());
            syncAgent.runSync();
            logger.info("Scheduled sync completed successfully at {}", java.time.LocalDateTime.now());
        } catch (SyncException e) {
            logger.error("Scheduled sync failed at {}", java.time.LocalDateTime.now(), e);
        } catch (Exception e) {
            logger.error("Unexpected error during scheduled sync at {}", java.time.LocalDateTime.now(), e);
        }
    }
    

    public void shutdown() {
        logger.info("Shutting down scheduler");
        scheduler.shutdown();
        
        try {
            // Give running tasks time to complete
            if (!scheduler.awaitTermination(10, TimeUnit.SECONDS)) {
                logger.warn("Scheduler did not terminate gracefully, forcing shutdown");
                scheduler.shutdownNow();
                
                // Wait a bit more for forced shutdown
                if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                    logger.error("Scheduler failed to terminate even after forced shutdown");
                }
            }
        } catch (InterruptedException e) {
            logger.warn("Scheduler shutdown interrupted", e);
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
        
        logger.info("Scheduler shutdown complete");
    }
    

    public boolean isEnabled() {
        return enabled;
    }
    

    public int getIntervalMinutes() {
        return intervalMinutes;
    }
}
