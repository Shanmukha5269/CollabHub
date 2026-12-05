package com.collabHub.integration.slack;

import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.Map;

@Component
public class SlackRestClient implements SlackApiClient {

    private final RestClient restClient;
    private final SlackProperties properties;

    public SlackRestClient(SlackProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        this.restClient = RestClient.builder()
                .baseUrl("https://slack.com/api/")
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public PostedSlackMessage postMessage(String channelId, String content, String clientMessageId) {
        JsonNode response = post("chat.postMessage", Map.of(
                "channel", channelId,
                "text", content,
                "client_msg_id", clientMessageId));
        String postedChannel = text(response, "channel");
        String timestamp = text(response, "ts");
        if (postedChannel == null || timestamp == null) {
            throw new SlackApiException("Slack chat.postMessage response did not contain channel and timestamp");
        }
        return new PostedSlackMessage(postedChannel, timestamp);
    }

    @Override
    public void updateMessage(String channelId, String timestamp, String content) {
        post("chat.update", Map.of(
                "channel", channelId,
                "ts", timestamp,
                "text", content));
    }

    @Override
    public void deleteMessage(String channelId, String timestamp) {
        post("chat.delete", Map.of(
                "channel", channelId,
                "ts", timestamp));
    }

    private JsonNode post(String method, Map<String, String> body) {
        if (properties.getBotToken() == null || properties.getBotToken().isBlank()) {
            throw new SlackApiException("Slack bot token is not configured");
        }

        try {
            JsonNode response = restClient
                    .post()
                    .uri(method)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getBotToken())
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);

            if (response == null || !response.path("ok").asBoolean()) {
                String error = response == null ? "empty response" : text(response, "error");
                if (error == null) error = "unknown_error";
                throw new SlackApiException("Slack API " + method + " failed: " + error);
            }
            return response;
        } catch (RestClientException exception) {
            throw new SlackApiException("Slack API request failed for " + method, exception);
        }
    }

    private String text(JsonNode node, String fieldName) {
        JsonNode value = node.path(fieldName);
        return value.isMissingNode() || value.isNull() ? null : value.asString();
    }
}
