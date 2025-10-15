package com.firesync;

import com.firesync.config.FirebaseConfig;
import com.firesync.config.GitHubConfig;
import com.firesync.exceptions.SyncException;
import com.firesync.models.GitHubIssue;
import com.firesync.scheduler.SyncScheduler;
import com.firesync.services.FirestoreService;
import com.firesync.services.GitHubService;
import com.firesync.services.SyncStateService;
import com.firesync.services.SyncTarget;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Properties;


public class GitHubFirestoreSync {
    private static final Logger logger = LoggerFactory.getLogger(GitHubFirestoreSync.class);
    
    private final GitHubService githubService;
    private final SyncTarget syncTarget;
    private final SyncStateService syncStateService;
    private final int issuesLimit;
    private final static String DEFAULT_ISSUES_LIMIT = "5";
    
    public GitHubFirestoreSync(Properties properties) throws IOException {
        // Initialize configuration
        GitHubConfig githubConfig = new GitHubConfig(properties);
        String firebaseProjectId = properties.getProperty("firebase.project.id");
        String serviceAccountPath = properties.getProperty("firebase.service.account.path");
        this.issuesLimit = Integer.parseInt(properties.getProperty("sync.issues.limit", DEFAULT_ISSUES_LIMIT));
        
        // Validate repository configuration
        if (githubConfig.getRepoOwner() == null || githubConfig.getRepoOwner().trim().isEmpty()) {
            throw new IllegalArgumentException("github.repo.owner must be configured");
        }
        if (githubConfig.getRepoName() == null || githubConfig.getRepoName().trim().isEmpty()) {
            throw new IllegalArgumentException("github.repo.name must be configured");
        }
        
        // Initialize Firebase
        if (firebaseProjectId == null || firebaseProjectId.trim().isEmpty()) {
            throw new IllegalArgumentException("firebase.project.id must be configured");
        }
        
        FirebaseConfig.initialize(firebaseProjectId, serviceAccountPath);
        
        // Initialize services
        this.githubService = new GitHubService(githubConfig);
        this.syncTarget = new FirestoreService(githubConfig.getRepoOwner(), githubConfig.getRepoName());
        this.syncStateService = new SyncStateService(githubConfig.getRepoOwner(), githubConfig.getRepoName());
        
        logger.info("GitHub-Firestore sync agent initialized for repository: {}/{}", 
                githubConfig.getRepoOwner(), githubConfig.getRepoName());
    }
    
    public static void main(String[] args) {
        try {
            // Parse CLI arguments
            CliArgs cliArgs = parseCliArgs(args);
            
            // Load configuration
            Properties properties = loadProperties();
            
            // Override with CLI arguments
            if (cliArgs.repoOwner != null) {
                properties.setProperty("github.repo.owner", cliArgs.repoOwner);
            }
            if (cliArgs.repoName != null) {
                properties.setProperty("github.repo.name", cliArgs.repoName);
            }
            
            // Create sync agent
            GitHubFirestoreSync syncAgent = new GitHubFirestoreSync(properties);
            
            // Create and start scheduler
            SyncScheduler scheduler = new SyncScheduler(syncAgent, properties);
            scheduler.start();
            
            // Keep the main thread alive if scheduler is enabled
            if (scheduler.isEnabled()) {
                logger.info("Scheduler is running. Press Ctrl+C to stop.");
                // Wait indefinitely until interrupted
                try {
                    Thread.currentThread().join();
                } catch (InterruptedException e) {
                    logger.info("Application interrupted, shutting down...");
                    Thread.currentThread().interrupt();
                }
            }
            
        } catch (Exception e) {
            logger.error("Application failed to start", e);
            System.exit(1);
        } finally {
            // Cleanup - give scheduler time to finish current task
            try {
                Thread.sleep(1000); // Brief delay to allow current sync to complete
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            FirebaseConfig.shutdown();
        }
    }
    

    public void runSync() throws SyncException {
        try {
            logger.info("Starting GitHub-to-Firestore sync");
            
            // Test connections
            if (!testConnections()) {
                throw new SyncException("Connection tests failed");
            }
            
            // Get last sync state for incremental sync
            SyncStateService.SyncState lastSyncState = syncStateService.getLastSyncState();
            
            // Fetch issues (incremental or full)
            List<GitHubIssue> issues = fetchIssues(lastSyncState);
            
            if (issues.isEmpty()) {
                logger.info("No new issues to sync");
                return;
            }
            
            // Store issues
            storeIssues(issues);
            
            // Update sync state
            updateSyncState(issues);
            
            logger.info("Sync completed successfully");
            
        } catch (Exception e) {
            logger.error("Sync failed", e);
            throw new SyncException("Sync operation failed", e);
        }
    }
    

    private boolean testConnections() {
        logger.info("Testing connections");
        
        // Test GitHub connection
        if (!githubService.testConnection()) {
            logger.error("GitHub connection test failed");
            return false;
        }
        logger.info("GitHub connection test passed");
        
        // Test Firebase connection (implicit through FirestoreService initialization)
        try {
            syncTarget.initialize();
            logger.info("Firebase connection test passed");
        } catch (Exception e) {
            logger.error("Firebase connection test failed", e);
            return false;
        }
        
        return true;
    }
    

    private List<GitHubIssue> fetchIssues(SyncStateService.SyncState lastSyncState) throws SyncException {
        try {
            List<GitHubIssue> issues;
            
            if (lastSyncState != null && lastSyncState.getLastSyncTimestamp() != null) {
                // Incremental sync
                logger.info("Performing incremental sync since {}", lastSyncState.getLastSyncTimestamp());
                issues = githubService.fetchIssuesSince(lastSyncState.getLastSyncTimestamp(), issuesLimit);
            } else {
                // Full sync
                logger.info("Performing full sync (no previous sync state)");
                issues = githubService.fetchRecentIssues(issuesLimit);
            }
            
            logger.info("Successfully fetched {} issues from GitHub", issues.size());
            return issues;
            
        } catch (IOException e) {
            throw new SyncException("Failed to fetch issues from GitHub", e);
        }
    }
    

    private void storeIssues(List<GitHubIssue> issues) throws SyncException {
        try {
            logger.info("Storing {} issues in {}", issues.size(), syncTarget.getTargetName());
            syncTarget.storeIssues(issues);
            logger.info("Successfully stored issues in {}", syncTarget.getTargetName());
        } catch (Exception e) {
            throw new SyncException("Failed to store issues in " + syncTarget.getTargetName(), e);
        }
    }
    

    private void updateSyncState(List<GitHubIssue> issues) throws SyncException {
        if (issues.isEmpty()) {
            return;
        }
        
        try {
            // Find the most recent issue
            GitHubIssue mostRecentIssue = issues.stream()
                    .max((i1, i2) -> i1.getUpdatedAt().compareTo(i2.getUpdatedAt()))
                    .orElse(issues.get(0));
            
            // Create new sync state
            SyncStateService.SyncState newSyncState = new SyncStateService.SyncState();
            newSyncState.setLastSyncTimestamp(LocalDateTime.now());
            newSyncState.setLastSyncedIssueId(mostRecentIssue.getId());
            newSyncState.setLastSyncedIssueUpdatedAt(mostRecentIssue.getUpdatedAt());
            
            // Update sync state
            syncStateService.updateSyncState(newSyncState);
            logger.info("Updated sync state: issueId={}, updatedAt={}", 
                    newSyncState.getLastSyncedIssueId(), newSyncState.getLastSyncedIssueUpdatedAt());
            
        } catch (Exception e) {
            throw new SyncException("Failed to update sync state", e);
        }
    }
    

    private static Properties loadProperties() throws IOException {
        Properties properties = new Properties();
        
        // Determine environment
        String env = System.getProperty("ENV", System.getenv("ENV"));
        if (env == null) {
            env = "dev"; // Default environment
        }
        
        // 1. Load base properties first (as defaults)
        try (var input = GitHubFirestoreSync.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (input != null) {
                properties.load(input);
                logger.info("Loaded base properties from: application.properties");
            } else {
                logger.warn("Base properties file not found: application.properties");
            }
        } catch (IOException e) {
            logger.warn("Error loading base properties file: application.properties", e);
        }
        
        // 2. Load environment-specific properties (override base values)
        String envPropertiesFile = "application-" + env + ".properties";
        try (var input = GitHubFirestoreSync.class.getClassLoader().getResourceAsStream(envPropertiesFile)) {
            if (input != null) {
                Properties envProperties = new Properties();
                envProperties.load(input);
                properties.putAll(envProperties); // Environment-specific overrides base
                logger.info("Loaded environment-specific properties from: {}", envPropertiesFile);
            } else {
                logger.debug("Environment-specific properties file not found: {}", envPropertiesFile);
            }
        } catch (IOException e) {
            logger.debug("Error loading environment-specific properties file: {}", envPropertiesFile, e);
        }
        
        // 3. Override with system properties (highest priority)
        properties.putAll(System.getProperties());
        
        return properties;
    }

    
    private static CliArgs parseCliArgs(String[] args) {
        CliArgs cliArgs = new CliArgs();
        
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            
            switch (arg) {
                case "--repo-owner":
                case "-o":
                    if (i + 1 < args.length) {
                        cliArgs.repoOwner = args[++i];
                    } else {
                        printUsageAndExit("Missing value for --repo-owner");
                    }
                    break;
                    
                case "--repo-name":
                case "-n":
                    if (i + 1 < args.length) {
                        cliArgs.repoName = args[++i];
                    } else {
                        printUsageAndExit("Missing value for --repo-name");
                    }
                    break;
                    
                case "--help":
                case "-h":
                    printUsageAndExit(null);
                    break;
                    
                default:
                    printUsageAndExit("Unknown argument: " + arg);
            }
        }
        
        return cliArgs;
    }
    

    private static void printUsageAndExit(String errorMessage) {
        if (errorMessage != null) {
            System.err.println("Error: " + errorMessage);
            System.err.println();
        }
        
        System.out.println("Usage: java -jar github-firestore-sync.jar [options]");
        System.out.println();
        System.out.println("Options:");
        System.out.println("  -o, --repo-owner <owner>    GitHub repository owner");
        System.out.println("  -n, --repo-name <name>      GitHub repository name");
        System.out.println("  -h, --help                  Show this help message");
        System.out.println();
        System.out.println("Environment Variables:");
        System.out.println("  ENV                         Environment (dev/staging/prod, default: dev)");
        System.out.println();
        System.out.println("Examples:");
        System.out.println("  java -jar sync.jar --repo-owner facebook --repo-name react");
        System.out.println("  java -jar sync.jar -o microsoft -n vscode");
        System.out.println("  ENV=prod java -jar sync.jar");
        
        System.exit(errorMessage != null ? 1 : 0);
    }

    private static class CliArgs {
        String repoOwner;
        String repoName;
    }
}