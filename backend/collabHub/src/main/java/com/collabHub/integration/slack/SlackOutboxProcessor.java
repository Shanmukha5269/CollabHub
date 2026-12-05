package com.collabHub.integration.slack;

import com.collabHub.integration.slack.entity.SlackChannelMapping;
import com.collabHub.integration.slack.entity.SlackMessageMapping;
import com.collabHub.integration.slack.entity.SlackOutboxEvent;
import com.collabHub.integration.slack.repository.SlackChannelMappingRepository;
import com.collabHub.integration.slack.repository.SlackMessageMappingRepository;
import com.collabHub.integration.slack.repository.SlackOutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class SlackOutboxProcessor {

    private static final int MAX_ATTEMPTS = 10;

    private final SlackApiClient slackApiClient;
    private final SlackChannelMappingRepository channelMappingRepository;
    private final SlackMessageMappingRepository messageMappingRepository;
    private final SlackOutboxEventRepository outboxRepository;

    @Transactional
    public void process(Long eventId) {
        SlackOutboxEvent event = outboxRepository.findByIdForUpdate(eventId).orElse(null);
        if (event == null || event.getStatus() != SlackOutboxEvent.Status.PENDING
                || event.getNextAttemptAt().isAfter(LocalDateTime.now())) {
            return;
        }

        try {
            switch (event.getAction()) {
                case CREATE -> create(event);
                case UPDATE -> update(event);
                case DELETE -> delete(event);
            }
            event.setStatus(SlackOutboxEvent.Status.SENT);
            event.setLastError(null);
        } catch (SlackApiException exception) {
            event.setAttempts(event.getAttempts() + 1);
            event.setLastError(truncate(exception.getMessage(), 1000));
            if (event.getAttempts() >= MAX_ATTEMPTS) {
                event.setStatus(SlackOutboxEvent.Status.DEAD);
            } else {
                long delaySeconds = Math.min(3600, 1L << Math.min(event.getAttempts(), 11));
                event.setNextAttemptAt(LocalDateTime.now().plusSeconds(delaySeconds));
            }
            log.error("Slack sync failed for outbox event {} (attempt {})",
                    eventId, event.getAttempts(), exception);
        }
        outboxRepository.save(event);
    }

    private void create(SlackOutboxEvent event) {
        if (messageMappingRepository.findByInternalMessageId(event.getMessageId()).isPresent()) {
            return;
        }
        SlackChannelMapping channelMapping = channelMappingRepository.findByChannelId(event.getChannelId())
                .orElse(null);
        if (channelMapping == null) {
            return;
        }
        String clientMessageId = UUID.nameUUIDFromBytes(
                ("collabhub-slack-" + event.getId()).getBytes(StandardCharsets.UTF_8)).toString();
        SlackApiClient.PostedSlackMessage posted = slackApiClient.postMessage(
                channelMapping.getSlackChannelId(), event.getContent(), clientMessageId);
        messageMappingRepository.save(SlackMessageMapping.builder()
                .internalMessageId(event.getMessageId())
                .internalChannelId(event.getChannelId())
                .slackChannelId(posted.channelId())
                .slackTimestamp(posted.timestamp())
                .build());
    }

    private void update(SlackOutboxEvent event) {
        SlackMessageMapping messageMapping = messageMappingRepository
                .findByInternalMessageId(event.getMessageId()).orElse(null);
        if (messageMapping == null) {
            create(event);
            return;
        }
        if (messageMapping.getOrigin() == SlackMessageMapping.Origin.SLACK) {
            return;
        }
        slackApiClient.updateMessage(messageMapping.getSlackChannelId(),
                messageMapping.getSlackTimestamp(), event.getContent());
    }

    private void delete(SlackOutboxEvent event) {
        SlackMessageMapping messageMapping = messageMappingRepository
                .findByInternalMessageId(event.getMessageId()).orElse(null);
        if (messageMapping == null) {
            return;
        }
        if (messageMapping.getOrigin() == SlackMessageMapping.Origin.COLLABHUB) {
            slackApiClient.deleteMessage(messageMapping.getSlackChannelId(), messageMapping.getSlackTimestamp());
        }
        messageMappingRepository.delete(messageMapping);
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
