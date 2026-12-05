package com.collabHub.integration.slack;

import com.collabHub.integration.slack.entity.SlackEventReceipt;
import com.collabHub.integration.slack.entity.SlackMessageMapping;
import com.collabHub.integration.slack.repository.SlackChannelMappingRepository;
import com.collabHub.integration.slack.repository.SlackEventReceiptRepository;
import com.collabHub.integration.slack.repository.SlackMessageMappingRepository;
import com.collabHub.common.exception.MessageNotFoundException;
import com.collabHub.message.dto.MessageResponseDTO;
import com.collabHub.message.service.MessageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
@Slf4j
public class SlackWebhookService {

    private static final int MAX_MESSAGE_LENGTH = 10000;

    private final ObjectMapper objectMapper;
    private final SlackProperties properties;
    private final SlackChannelMappingRepository channelMappingRepository;
    private final SlackMessageMappingRepository messageMappingRepository;
    private final SlackEventReceiptRepository eventReceiptRepository;
    private final MessageService messageService;

    @Transactional
    public String processVerifiedRequest(String rawBody) {
        JsonNode payload = readPayload(rawBody);
        if ("url_verification".equals(text(payload, "type"))) {
            String challenge = text(payload, "challenge");
            if (challenge == null || challenge.isBlank()) {
                throw new IllegalArgumentException("Slack URL verification challenge is missing");
            }
            return challenge;
        }
        if (!"event_callback".equals(text(payload, "type"))) {
            return null;
        }

        String eventId = text(payload, "event_id");
        if (eventId == null || eventId.isBlank() || eventId.length() > 100) {
            throw new IllegalArgumentException("Slack event_id is missing or invalid");
        }
        if (eventReceiptRepository.existsById(eventId)) {
            return null;
        }

        processEvent(payload.path("event"));
        eventReceiptRepository.save(SlackEventReceipt.builder().eventId(eventId).build());
        return null;
    }

    private void processEvent(JsonNode event) {
        if (!"message".equals(text(event, "type"))) {
            return;
        }

        String subtype = text(event, "subtype");
        if ("message_changed".equals(subtype)) {
            processEdit(event);
        } else if ("message_deleted".equals(subtype)) {
            processDelete(event);
        } else if (subtype == null) {
            processCreate(event);
        }
    }

    private void processCreate(JsonNode event) {
        if (text(event, "bot_id") != null) {
            return;
        }
        String channelId = text(event, "channel");
        String timestamp = text(event, "ts");
        String content = text(event, "text");
        if (channelId == null || timestamp == null || !isImportableContent(content)) {
            return;
        }

        var mapping = channelMappingRepository.findBySlackChannelId(channelId).orElse(null);
        if (mapping == null) return;
        if (messageMappingRepository.findBySlackChannelIdAndSlackTimestamp(channelId, timestamp).isPresent()) {
            return;
        }

        String integrationUserEmail = requireIntegrationUserEmail();
        MessageResponseDTO message = messageService.importSlackMessage(
                mapping.getChannel().getId(), content, integrationUserEmail);
        messageMappingRepository.save(SlackMessageMapping.builder()
                .internalMessageId(message.getId())
                .internalChannelId(message.getChannelId())
                .slackChannelId(channelId)
                .slackTimestamp(timestamp)
                .origin(SlackMessageMapping.Origin.SLACK)
                .build());
    }

    private void processEdit(JsonNode event) {
        JsonNode message = event.path("message");
        String channelId = text(event, "channel");
        String timestamp = text(message, "ts");
        String content = text(message, "text");
        if (channelId == null || timestamp == null || !isImportableContent(content)) {
            return;
        }

        SlackMessageMapping mapping = messageMappingRepository
                .findBySlackChannelIdAndSlackTimestamp(channelId, timestamp).orElse(null);
        if (mapping == null) {
            return;
        }
        try {
            messageService.updateSlackMessage(mapping.getInternalChannelId(), mapping.getInternalMessageId(),
                    content, requireIntegrationUserEmail());
        } catch (MessageNotFoundException exception) {
            messageMappingRepository.delete(mapping);
            log.warn("Removed stale Slack message mapping for internal message {}",
                    mapping.getInternalMessageId());
        }
    }

    private void processDelete(JsonNode event) {
        String channelId = text(event, "channel");
        String timestamp = text(event, "deleted_ts");
        if (channelId == null || timestamp == null) {
            return;
        }

        SlackMessageMapping mapping = messageMappingRepository
                .findBySlackChannelIdAndSlackTimestamp(channelId, timestamp).orElse(null);
        if (mapping == null) {
            return;
        }
        try {
            messageService.deleteSlackMessage(mapping.getInternalChannelId(), mapping.getInternalMessageId(),
                    requireIntegrationUserEmail());
        } catch (MessageNotFoundException exception) {
            log.warn("Slack deleted a message that no longer exists in CollabHub: {}",
                    mapping.getInternalMessageId());
        }
        messageMappingRepository.delete(mapping);
    }

    private String requireIntegrationUserEmail() {
        if (properties.getIntegrationUserEmail() == null || properties.getIntegrationUserEmail().isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Slack integration user is not configured");
        }
        return properties.getIntegrationUserEmail();
    }

    private boolean isImportableContent(String content) {
        if (content == null || content.isBlank()) {
            return false;
        }
        if (content.length() > MAX_MESSAGE_LENGTH) {
            log.warn("Ignored Slack message exceeding the CollabHub message length limit");
            return false;
        }
        return true;
    }

    private JsonNode readPayload(String rawBody) {
        try {
            return objectMapper.readTree(rawBody);
        } catch (tools.jackson.core.JacksonException exception) {
            throw new IllegalArgumentException("Invalid Slack request JSON", exception);
        }
    }

    private String text(JsonNode node, String fieldName) {
        JsonNode value = node.path(fieldName);
        return value.isMissingNode() || value.isNull() ? null : value.asString();
    }
}
