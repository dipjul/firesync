package com.firesync.services;

import com.firesync.config.FirebaseConfig;
import com.firesync.utils.RetryUtil;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.Firestore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import com.google.cloud.Timestamp;


public class SyncStateService {
    private static final Logger logger = LoggerFactory.getLogger(SyncStateService.class);
    private static final String COLLECTION_NAME = "sync_state";
    
    private final Firestore firestore;
    private final String repoOwner;
    private final String repoName;
    
    public SyncStateService(String repoOwner, String repoName) {
        this.firestore = FirebaseConfig.getFirestore();
        this.repoOwner = repoOwner;
        this.repoName = repoName;
    }
    

    private String getDocumentId() {
        return String.format("%s_%s_sync_state", 
            repoOwner.toLowerCase().replace("-", "_"), 
            repoName.toLowerCase().replace("-", "_"));
    }
    

    public SyncState getLastSyncState() throws Exception {
        return RetryUtil.executeWithRetry(() -> {
            try {
                DocumentReference docRef = firestore.collection(COLLECTION_NAME).document(getDocumentId());
                var document = docRef.get().get();
                
                if (!document.exists()) {
                    logger.info("No previous sync state found, starting fresh");
                    return null;
                }
                
                Map<String, Object> data = document.getData();
                if (data == null) {
                    return null;
                }
                
                SyncState state = new SyncState();
                
                // Convert Timestamp to LocalDateTime
                Timestamp lastSyncTs = (Timestamp) data.get("lastSyncTimestamp");
                if (lastSyncTs != null) {
                    state.setLastSyncTimestamp(lastSyncTs.toDate().toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDateTime());
                }
                
                state.setLastSyncedIssueId((Long) data.get("lastSyncedIssueId"));
                
                Timestamp lastUpdatedTs = (Timestamp) data.get("lastSyncedIssueUpdatedAt");
                if (lastUpdatedTs != null) {
                    state.setLastSyncedIssueUpdatedAt(lastUpdatedTs.toDate().toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDateTime());
                }
                
                logger.info("Retrieved last sync state: issueId={}, updatedAt={}", 
                    state.getLastSyncedIssueId(), state.getLastSyncedIssueUpdatedAt());
                
                return state;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Operation interrupted", e);
            } catch (ExecutionException e) {
                throw new RuntimeException("Firestore operation failed", e);
            }
        }, 3, 2);
    }
    

    public void updateSyncState(SyncState state) throws Exception {
        if (state == null) {
            logger.warn("Attempted to update sync state with null value");
            return;
        }
        
        RetryUtil.executeWithRetry(() -> {
            try {
                DocumentReference docRef = firestore.collection(COLLECTION_NAME).document(getDocumentId());
                Map<String, Object> data = new HashMap<>();
                
                // Convert LocalDateTime to Timestamp for Firestore
                if (state.getLastSyncTimestamp() != null) {
                    data.put("lastSyncTimestamp", Timestamp.of(java.sql.Timestamp.valueOf(state.getLastSyncTimestamp())));
                }
                data.put("lastSyncedIssueId", state.getLastSyncedIssueId());
                if (state.getLastSyncedIssueUpdatedAt() != null) {
                    data.put("lastSyncedIssueUpdatedAt", Timestamp.of(java.sql.Timestamp.valueOf(state.getLastSyncedIssueUpdatedAt())));
                }
                data.put("updatedAt", Timestamp.now());
                
                docRef.set(data).get();
                
                logger.info("Updated sync state: issueId={}, updatedAt={}", 
                    state.getLastSyncedIssueId(), state.getLastSyncedIssueUpdatedAt());
                
                return null;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Operation interrupted", e);
            } catch (ExecutionException e) {
                throw new RuntimeException("Firestore operation failed", e);
            }
        }, 3, 2);
    }

    public void clearSyncState() throws Exception {
        RetryUtil.executeWithRetry(() -> {
            try {
                DocumentReference docRef = firestore.collection(COLLECTION_NAME).document(getDocumentId());
                docRef.delete().get();
                
                logger.info("Cleared sync state");
                return null;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Operation interrupted", e);
            } catch (ExecutionException e) {
                throw new RuntimeException("Firestore operation failed", e);
            }
        }, 3, 2);
    }

    public static class SyncState {
        private LocalDateTime lastSyncTimestamp;
        private Long lastSyncedIssueId;
        private LocalDateTime lastSyncedIssueUpdatedAt;
        
        public LocalDateTime getLastSyncTimestamp() {
            return lastSyncTimestamp;
        }
        
        public void setLastSyncTimestamp(LocalDateTime lastSyncTimestamp) {
            this.lastSyncTimestamp = lastSyncTimestamp;
        }
        
        public Long getLastSyncedIssueId() {
            return lastSyncedIssueId;
        }
        
        public void setLastSyncedIssueId(Long lastSyncedIssueId) {
            this.lastSyncedIssueId = lastSyncedIssueId;
        }
        
        public LocalDateTime getLastSyncedIssueUpdatedAt() {
            return lastSyncedIssueUpdatedAt;
        }
        
        public void setLastSyncedIssueUpdatedAt(LocalDateTime lastSyncedIssueUpdatedAt) {
            this.lastSyncedIssueUpdatedAt = lastSyncedIssueUpdatedAt;
        }
        
        @Override
        public String toString() {
            return "SyncState{" +
                    "lastSyncTimestamp=" + lastSyncTimestamp +
                    ", lastSyncedIssueId=" + lastSyncedIssueId +
                    ", lastSyncedIssueUpdatedAt=" + lastSyncedIssueUpdatedAt +
                    '}';
        }
    }
}
