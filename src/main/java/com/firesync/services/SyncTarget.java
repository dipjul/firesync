package com.firesync.services;

import com.firesync.models.GitHubIssue;

import java.util.List;

/**
 *  Interface for different sync targets (Firestore, JIRA, etc.).
 * This design pattern allows for easy extension to other systems.
 */
public interface SyncTarget {
    

    void storeIssues(List<GitHubIssue> issues) throws Exception;
    

    boolean issueExists(Long issueId) throws Exception;
    

    public abstract String getTargetName();
    

    default void initialize() throws Exception {
        // Default implementation does nothing
        // implemented classes can override for custom initialization
    }
    

    default void shutdown() throws Exception {
        // Default implementation does nothing
        // implemented classes can override for custom cleanup
    }
}
