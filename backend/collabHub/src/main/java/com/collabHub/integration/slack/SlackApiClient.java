package com.collabHub.integration.slack;

public interface SlackApiClient {

    PostedSlackMessage postMessage(String channelId, String content, String clientMessageId);

    void updateMessage(String channelId, String timestamp, String content);

    void deleteMessage(String channelId, String timestamp);

    record PostedSlackMessage(String channelId, String timestamp) {
    }
}
