package com.collabHub.integration.slack;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.slack")
@Getter
@Setter
public class SlackProperties {

    private String botToken = "";
    private String signingSecret = "";
    private String integrationUserEmail = "";
}
