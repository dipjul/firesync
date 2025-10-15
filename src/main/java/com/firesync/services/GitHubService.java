package com.firesync.services;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.firesync.config.GitHubConfig;
import com.firesync.models.GitHubIssue;
import com.firesync.utils.RetryUtil;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.TimeUnit;


public class GitHubService {
    private static final Logger logger = LoggerFactory.getLogger(GitHubService.class);
    private static final DateTimeFormatter ISO_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'");
    
    private final GitHubConfig config;
    private final OkHttpClient httpClient;
    private final ObjectMapper objectMapper;
    
    public GitHubService(GitHubConfig config) {
        this.config = config;
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
    }
    

    public List<GitHubIssue> fetchRecentIssues(int limit) throws IOException {
        String url = buildApiUrl(limit);
        logger.info("Fetching {} most recent issues from {}/{}", limit, config.getRepoOwner(), config.getRepoName());
        
        return RetryUtil.executeWithRetry(() -> {
            try {
                return fetchIssuesFromUrl(url);
            } catch (IOException e) {
                if (RetryUtil.isRetryableException(e)) {
                    throw new RuntimeException("Retryable error occurred", e);
                }
                throw new RuntimeException("Non-retryable error occurred", e);
            }
        }, 3, 2);
    }
    

    public List<GitHubIssue> fetchIssuesSince(LocalDateTime since, int limit) throws IOException {
        String url = buildApiUrlWithSince(since, limit);
        logger.info("Fetching {} issues updated since {} from {}/{}", limit, since, config.getRepoOwner(), config.getRepoName());
        
        return RetryUtil.executeWithRetry(() -> {
            try {
                return fetchIssuesFromUrl(url);
            } catch (IOException e) {
                if (RetryUtil.isRetryableException(e)) {
                    throw new RuntimeException("Retryable error occurred", e);
                }
                throw new RuntimeException("Non-retryable error occurred", e);
            }
        }, 3, 2);
    }
    

    private String buildApiUrl(int limit) {
        return String.format("%s/repos/%s/%s/issues?state=all&sort=updated&direction=desc&per_page=%d",
                config.getBaseUrl(), config.getRepoOwner(), config.getRepoName(), limit);
    }
    

    private String buildApiUrlWithSince(LocalDateTime since, int limit) {
        String sinceParam = since.format(ISO_FORMATTER);
        return String.format("%s/repos/%s/%s/issues?state=all&sort=updated&direction=desc&per_page=%d&since=%s",
                config.getBaseUrl(), config.getRepoOwner(), config.getRepoName(), limit, sinceParam);
    }
    

    private List<GitHubIssue> fetchIssuesFromUrl(String url) throws IOException {
        Request.Builder requestBuilder = new Request.Builder()
                .url(url)
                .addHeader("Accept", "application/vnd.github.v3+json")
                .addHeader("User-Agent", "GitHub-Firestore-Sync/1.0");
        
        // Add authentication header if token is provided
        if (config.hasToken()) {
            requestBuilder.addHeader("Authorization", "token " + config.getToken());
        }
        
        Request request = requestBuilder.build();
        
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                String errorBody = response.body() != null ? response.body().string() : "No error details";
                throw new IOException(String.format("GitHub API request failed: %d %s. Response: %s", 
                        response.code(), response.message(), errorBody));
            }
            
            if (response.body() == null) {
                throw new IOException("Empty response body from GitHub API");
            }
            
            String responseBody = response.body().string();
            logger.debug("GitHub API response: {}", responseBody);
            
            List<GitHubIssue> issues = objectMapper.readValue(responseBody, new TypeReference<List<GitHubIssue>>() {});
            logger.info("Successfully fetched {} issues from GitHub", issues.size());
            
            return issues;
        }
    }
    
    public boolean testConnection() {
        try {
            String testUrl = config.getApiUrl();
            Request request = new Request.Builder()
                    .url(testUrl)
                    .addHeader("Accept", "application/vnd.github.v3+json")
                    .addHeader("User-Agent", "GitHub-Firestore-Sync/1.0")
                    .build();
            
            if (config.hasToken()) {
                request = request.newBuilder()
                        .addHeader("Authorization", "token " + config.getToken())
                        .build();
            }
            
            try (Response response = httpClient.newCall(request).execute()) {
                return response.isSuccessful();
            }
        } catch (Exception e) {
            logger.warn("GitHub connection test failed for repository: {}/{}", config.getRepoOwner(), config.getRepoName(), e);
            return false;
        }
    }
}
