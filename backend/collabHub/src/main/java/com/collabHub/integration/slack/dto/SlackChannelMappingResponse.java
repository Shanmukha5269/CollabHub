package com.collabHub.integration.slack.dto;

import lombok.Builder;

@Builder
public record SlackChannelMappingResponse(
        Long channelId,
        String channelName,
        String slackChannelId) {
}
