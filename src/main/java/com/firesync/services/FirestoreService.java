package com.firesync.services;

import com.firesync.config.FirebaseConfig;
import com.firesync.models.GitHubIssue;
import com.firesync.utils.RetryUtil;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.WriteBatch;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.stream.Collectors;


public class FirestoreService implements SyncTarget {
    private static final Logger logger = LoggerFactory.getLogger(FirestoreService.class);
    
    private final Firestore firestore;
    private final String repoOwner;
    private final String repoName;
    
    public FirestoreService(String repoOwner, String repoName) {
        this.firestore = FirebaseConfig.getFirestore();
        this.repoOwner = repoOwner;
        this.repoName = repoName;
    }
    

    private String getCollectionName() {
        return String.format("%s_%s_issues", 
            repoOwner.toLowerCase().replace("-", "_"), 
            repoName.toLowerCase().replace("-", "_"));
    }
    
    @Override
    public void storeIssues(List<GitHubIssue> issues) throws Exception {
        if (issues == null || issues.isEmpty()) {
            logger.info("No issues to store");
            return;
        }
        
        logger.info("Storing {} issues in Firestore", issues.size());
        
        // Filter out issues that already exist
        List<GitHubIssue> newIssues = filterNewIssues(issues);
        
        if (newIssues.isEmpty()) {
            logger.info("All issues already exist in Firestore, skipping storage");
            return;
        }
        
            logger.info("Storing {} new issues in Firestore collection: {}", newIssues.size(), getCollectionName());
            
            // Use batch writes for better performance
            RetryUtil.executeWithRetry(() -> {
                try {
                    WriteBatch batch = firestore.batch();
                    
                    for (GitHubIssue issue : newIssues) {
                        DocumentReference docRef = firestore.collection(getCollectionName())
                                .document(issue.getId().toString());
                        
                        Map<String, Object> document = convertToDocument(issue);
                        batch.set(docRef, document);
                    }
                    
                    batch.commit().get();
                    logger.info("Successfully stored {} issues in Firestore collection: {}", newIssues.size(), getCollectionName());
                    return null;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Operation interrupted", e);
            } catch (ExecutionException e) {
                throw new RuntimeException("Firestore operation failed", e);
            }
        }, 3, 2);
    }
    
    @Override
    public boolean issueExists(Long issueId) throws Exception {
        if (issueId == null) {
            return false;
        }
        
            return RetryUtil.executeWithRetry(() -> {
                try {
                    DocumentReference docRef = firestore.collection(getCollectionName())
                            .document(issueId.toString());
                    
                    return docRef.get().get().exists();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException("Operation interrupted", e);
                } catch (ExecutionException e) {
                    throw new RuntimeException("Firestore operation failed", e);
                }
            }, 3, 2);
    }
    
    @Override
    public String getTargetName() {
        return "Firestore";
    }
    

    private List<GitHubIssue> filterNewIssues(List<GitHubIssue> issues) {
        return issues.stream()
                .filter(issue -> {
                    try {
                        return !issueExists(issue.getId());
                    } catch (Exception e) {
                        logger.warn("Error checking if issue {} exists, including it anyway", issue.getId(), e);
                        return true; // Include the issue if we can't check
                    }
                })
                .collect(Collectors.toList());
    }
    

    private Map<String, Object> convertToDocument(GitHubIssue issue) {
        Map<String, Object> document = new HashMap<>();
        document.put("id", issue.getId());
        document.put("title", issue.getTitle());
        document.put("state", issue.getState());
        document.put("htmlUrl", issue.getHtmlUrl());
        
        // Convert LocalDateTime to Timestamp for Firestore compatibility
        if (issue.getCreatedAt() != null) {
            document.put("createdAt", com.google.cloud.Timestamp.of(java.sql.Timestamp.valueOf(issue.getCreatedAt())));
        }
        if (issue.getUpdatedAt() != null) {
            document.put("updatedAt", com.google.cloud.Timestamp.of(java.sql.Timestamp.valueOf(issue.getUpdatedAt())));
        }
        
        document.put("syncedAt", com.google.cloud.Timestamp.now());
        return document;
    }
    

    public long getIssueCount() throws Exception {
        return RetryUtil.executeWithRetry(() -> {
            try {
                return firestore.collection(getCollectionName()).get().get().size();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Operation interrupted", e);
            } catch (ExecutionException e) {
                throw new RuntimeException("Firestore operation failed", e);
            }
        }, 3, 2);
    }
    

    public void deleteAllIssues() throws Exception {
        RetryUtil.executeWithRetry(() -> {
            try {
                WriteBatch batch = firestore.batch();
                
                firestore.collection(getCollectionName()).get().get().getDocuments()
                        .forEach(doc -> batch.delete(doc.getReference()));
                
                batch.commit().get();
                logger.info("All issues deleted from Firestore collection: {}", getCollectionName());
                return null;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Operation interrupted", e);
            } catch (ExecutionException e) {
                throw new RuntimeException("Firestore operation failed", e);
            }
        }, 3, 2);
    }
        
}