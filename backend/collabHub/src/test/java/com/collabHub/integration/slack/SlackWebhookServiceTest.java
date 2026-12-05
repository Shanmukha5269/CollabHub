package com.collabHub.integration.slack;

import com.collabHub.channel.entity.Channel;
import com.collabHub.integration.slack.entity.SlackChannelMapping;
import com.collabHub.integration.slack.entity.SlackEventReceipt;
import com.collabHub.integration.slack.entity.SlackMessageMapping;
import com.collabHub.integration.slack.repository.SlackChannelMappingRepository;
import com.collabHub.integration.slack.repository.SlackEventReceiptRepository;
import com.collabHub.integration.slack.repository.SlackMessageMappingRepository;
import com.collabHub.message.dto.MessageResponseDTO;
import com.collabHub.message.service.MessageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

@ExtendWith(MockitoExtension.class)
class SlackWebhookServiceTest {

    private static final String EVENT = """
            {"type":"event_callback","event_id":"Ev123","event":{"type":"message","channel":"C12345","ts":"123.456","text":"hello","user":"U123"}}
            """;

    @Mock
    private SlackChannelMappingRepository channelMappingRepository;
    @Mock
    private SlackMessageMappingRepository messageMappingRepository;
    @Mock
    private SlackEventReceiptRepository eventReceiptRepository;
    @Mock
    private MessageService messageService;

    private ObjectMapper objectMapper;
    private SlackProperties properties;
    private SlackWebhookService service;

    @BeforeEach
    void setUp() {
        objectMapper = JsonMapper.builder().build();
        properties = new SlackProperties();
        properties.setIntegrationUserEmail("integration@example.com");
        service = new SlackWebhookService(objectMapper, properties, channelMappingRepository,
                messageMappingRepository, eventReceiptRepository, messageService);
    }

    @Test
    void importsSlackMessageAndStoresItsMapping() {
        Channel channel = Channel.builder().id(7L).name("general").build();
        when(eventReceiptRepository.existsById("Ev123")).thenReturn(false);
        when(channelMappingRepository.findBySlackChannelId("C12345"))
                .thenReturn(Optional.of(SlackChannelMapping.builder()
                        .channel(channel).slackChannelId("C12345").build()));
        when(messageMappingRepository.findBySlackChannelIdAndSlackTimestamp("C12345", "123.456"))
                .thenReturn(Optional.empty());
        when(messageService.importSlackMessage(7L, "hello", "integration@example.com"))
                .thenReturn(MessageResponseDTO.builder().id(11L).channelId(7L).build());

        service.processVerifiedRequest(EVENT);

        ArgumentCaptor<SlackMessageMapping> mappingCaptor = ArgumentCaptor.forClass(SlackMessageMapping.class);
        verify(messageMappingRepository).save(mappingCaptor.capture());
        assertEquals(11L, mappingCaptor.getValue().getInternalMessageId());
        assertEquals(SlackMessageMapping.Origin.SLACK, mappingCaptor.getValue().getOrigin());
        verify(eventReceiptRepository).save(any(SlackEventReceipt.class));
    }

    @Test
    void duplicateSlackEventIsAcknowledgedWithoutImportingTwice() {
        when(eventReceiptRepository.existsById("Ev123")).thenReturn(true);

        service.processVerifiedRequest(EVENT);

        verify(messageService, never()).importSlackMessage(any(), any(), any());
        verify(eventReceiptRepository, never()).save(any(SlackEventReceipt.class));
    }

    @Test
    void answersSlackUrlVerificationChallenge() {
        String body = "{\"type\":\"url_verification\",\"challenge\":\"verify-me\"}";

        assertEquals("verify-me", service.processVerifiedRequest(body));
        verify(eventReceiptRepository, never()).save(any(SlackEventReceipt.class));
    }

    @Test
    void appliesSlackMessageEditsToLinkedMessages() {
        String body = """
                {"type":"event_callback","event_id":"EvEdit","event":{"type":"message","subtype":"message_changed","channel":"C12345","message":{"ts":"123.456","text":"edited"}}}
                """;
        when(eventReceiptRepository.existsById("EvEdit")).thenReturn(false);
        when(messageMappingRepository.findBySlackChannelIdAndSlackTimestamp("C12345", "123.456"))
                .thenReturn(Optional.of(linkedMessage()));

        service.processVerifiedRequest(body);

        verify(messageService).updateSlackMessage(7L, 11L, "edited", "integration@example.com");
        verify(eventReceiptRepository).save(any(SlackEventReceipt.class));
    }

    @Test
    void appliesSlackMessageDeletionsToLinkedMessages() {
        String body = """
                {"type":"event_callback","event_id":"EvDelete","event":{"type":"message","subtype":"message_deleted","channel":"C12345","deleted_ts":"123.456"}}
                """;
        SlackMessageMapping mapping = linkedMessage();
        when(eventReceiptRepository.existsById("EvDelete")).thenReturn(false);
        when(messageMappingRepository.findBySlackChannelIdAndSlackTimestamp("C12345", "123.456"))
                .thenReturn(Optional.of(mapping));

        service.processVerifiedRequest(body);

        verify(messageService).deleteSlackMessage(7L, 11L, "integration@example.com");
        verify(messageMappingRepository).delete(mapping);
        verify(eventReceiptRepository).save(any(SlackEventReceipt.class));
    }

    private SlackMessageMapping linkedMessage() {
        return SlackMessageMapping.builder()
                .internalMessageId(11L)
                .internalChannelId(7L)
                .slackChannelId("C12345")
                .slackTimestamp("123.456")
                .origin(SlackMessageMapping.Origin.SLACK)
                .build();
    }
}
