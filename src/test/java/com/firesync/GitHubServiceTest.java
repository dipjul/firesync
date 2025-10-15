package com.firesync;

import com.firesync.config.GitHubConfig;
import com.firesync.models.GitHubIssue;
import com.firesync.services.GitHubService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Disabled;

import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for GitHubService.
 * Note: Some tests are disabled as they require actual GitHub API access.
 */
class GitHubServiceTest {
    
    private GitHubService githubService;
    
    @BeforeEach
    void setUp() {
        Properties properties = new Properties();
        properties.setProperty("github.api.base.url", "https://api.github.com");
        properties.setProperty("github.repo.owner", "facebook");
        properties.setProperty("github.repo.name", "react");
        
        GitHubConfig config = new GitHubConfig(properties);
        githubService = new GitHubService(config);
    }
    
    @Test
    void testGitHubConfigCreation() {
        Properties properties = new Properties();
        properties.setProperty("github.api.base.url", "https://api.github.com");
        properties.setProperty("github.token", "test-token");
        properties.setProperty("github.repo.owner", "facebook");
        properties.setProperty("github.repo.name", "react");
        
        GitHubConfig config = new GitHubConfig(properties);
        
        assertEquals("https://api.github.com", config.getBaseUrl());
        assertEquals("test-token", config.getToken());
        assertEquals("facebook", config.getRepoOwner());
        assertEquals("react", config.getRepoName());
        assertTrue(config.hasToken());
        assertEquals("https://api.github.com/repos/facebook/react", config.getApiUrl());
    }
    
    @Test
    void testGitHubConfigWithoutToken() {
        Properties properties = new Properties();
        properties.setProperty("github.api.base.url", "https://api.github.com");
        properties.setProperty("github.repo.owner", "test-owner");
        properties.setProperty("github.repo.name", "test-repo");
        
        GitHubConfig config = new GitHubConfig(properties);
        
        assertFalse(config.hasToken());
        assertEquals("https://api.github.com/repos/test-owner/test-repo", config.getApiUrl());
    }
    
    @Test
    @Disabled("Requires actual GitHub API access")
    void testFetchRecentIssues() throws Exception {
        List<GitHubIssue> issues = githubService.fetchRecentIssues(5);
        
        assertNotNull(issues);
        assertTrue(issues.size() <= 5);
        
        for (GitHubIssue issue : issues) {
            assertNotNull(issue.getId());
            assertNotNull(issue.getTitle());
            assertNotNull(issue.getState());
            assertNotNull(issue.getHtmlUrl());
            assertNotNull(issue.getCreatedAt());
        }
    }
    
    @Test
    @Disabled("Requires actual GitHub API access")
    void testConnection() {
        assertTrue(githubService.testConnection());
    }
}
