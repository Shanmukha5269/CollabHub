package com.collabHub.integration.jira;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.jira")
@Getter
@Setter
public class JiraProperties {

    private String baseUrl = "";
    private String email = "";
    private String apiToken = "";
    private String webhookSecret = "";
    private String integrationUserEmail = "";
    private long outboxPollIntervalMs = 3000;

    public boolean hasApiCredentials() {
        return hasText(baseUrl) && hasText(email) && hasText(apiToken);
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
