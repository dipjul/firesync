package com.firesync.config;

import java.util.Properties;


public class GitHubConfig {
    private final String baseUrl;
    private final String token;
    private final String repoOwner;
    private final String repoName;
    
    private final static String DEFAULT_BASE_URL = "https://api.github.com";
    private final static String EMPTY_STRING = "";

    public GitHubConfig(Properties properties) {
        this.baseUrl = properties.getProperty("github.api.base.url", DEFAULT_BASE_URL);
        this.token = properties.getProperty("github.token", EMPTY_STRING);
        this.repoOwner = properties.getProperty("github.repo.owner", EMPTY_STRING);
        this.repoName = properties.getProperty("github.repo.name", EMPTY_STRING);
    }

    public GitHubConfig(String baseUrl, String token, String repoOwner, String repoName) {
        this.baseUrl = baseUrl;
        this.token = token;
        this.repoOwner = repoOwner;
        this.repoName = repoName;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public String getToken() {
        return token;
    }

    public String getRepoOwner() {
        return repoOwner;
    }

    public String getRepoName() {
        return repoName;
    }

    public boolean hasToken() {
        return token != null && !token.trim().isEmpty();
    }
    
    public String getApiUrl() {
        return baseUrl + "/repos/" + repoOwner + "/" + repoName;
    }
}
