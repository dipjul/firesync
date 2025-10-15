package com.firesync.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.firestore.Firestore;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.cloud.FirestoreClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;


public class FirebaseConfig {
    private static final Logger logger = LoggerFactory.getLogger(FirebaseConfig.class);
    private static Firestore firestore;
    private static boolean initialized = false;


    public static void initialize(String projectId, String serviceAccountPath) throws IOException {
        if (initialized) {
            logger.info("Firebase already initialized");
            return;
        }

        logger.info("Initializing Firebase with project ID: {}", projectId);
        
        try (InputStream serviceAccount = new FileInputStream(serviceAccountPath)) {
            GoogleCredentials credentials = GoogleCredentials.fromStream(serviceAccount);
            
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(credentials)
                    .setProjectId(projectId)
                    .build();

            FirebaseApp.initializeApp(options);
            firestore = FirestoreClient.getFirestore();
            initialized = true;
            
            logger.info("Firebase initialized successfully");
        } catch (IOException e) {
            logger.error("Failed to initialize Firebase", e);
            throw new IOException("Failed to initialize Firebase: " + e.getMessage(), e);
        }
    }


    public static Firestore getFirestore() {
        if (!initialized || firestore == null) {
            throw new IllegalStateException("Firebase not initialized. Call initialize() first.");
        }
        return firestore;
    }


    public static boolean isInitialized() {
        return initialized;
    }


    public static void shutdown() {
        if (initialized && firestore != null) {
            try {
                firestore.close();
                logger.info("Firestore client closed");
            } catch (Exception e) {
                logger.warn("Error closing Firestore client", e);
            }
        }
        initialized = false;
    }
}
