package com.collabHub.integration.slack;

import com.collabHub.integration.slack.entity.SlackChannelMapping;
import com.collabHub.integration.slack.entity.SlackMessageMapping;
import com.collabHub.integration.slack.entity.SlackOutboxEvent;
import com.collabHub.integration.slack.repository.SlackChannelMappingRepository;
import com.collabHub.integration.slack.repository.SlackMessageMappingRepository;
import com.collabHub.integration.slack.repository.SlackOutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;

@ExtendWith(MockitoExtension.class)
class SlackOutboxProcessorTest {

    @Mock
    private SlackApiClient slackApiClient;
    @Mock
    private SlackChannelMappingRepository channelMappingRepository;
    @Mock
    private SlackMessageMappingRepository messageMappingRepository;
    @Mock
    private SlackOutboxEventRepository outboxRepository;
    @InjectMocks
    private SlackOutboxProcessor processor;

    @Test
    void sendsCreateAndPersistsTheSlackMessageLink() {
        SlackOutboxEvent event = pendingEvent(SlackOutboxEvent.Action.CREATE);
        when(outboxRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(event));
        when(messageMappingRepository.findByInternalMessageId(9L)).thenReturn(Optional.empty());
        when(channelMappingRepository.findByChannelId(3L)).thenReturn(Optional.of(
                SlackChannelMapping.builder().slackChannelId("C01234567").build()));
        when(slackApiClient.postMessage(any(), any(), any()))
                .thenReturn(new SlackApiClient.PostedSlackMessage("C01234567", "123.456"));

        processor.process(1L);

        assertEquals(SlackOutboxEvent.Status.SENT, event.getStatus());
        ArgumentCaptor<SlackMessageMapping> mappingCaptor = ArgumentCaptor.forClass(SlackMessageMapping.class);
        verify(messageMappingRepository).save(mappingCaptor.capture());
        assertEquals(9L, mappingCaptor.getValue().getInternalMessageId());
        assertEquals("123.456", mappingCaptor.getValue().getSlackTimestamp());
        assertEquals(SlackMessageMapping.Origin.COLLABHUB, mappingCaptor.getValue().getOrigin());
    }

    @Test
    void retriesFailedSlackApiCallsWithoutFailingTheOutboxTransaction() {
        SlackOutboxEvent event = pendingEvent(SlackOutboxEvent.Action.CREATE);
        when(outboxRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(event));
        when(messageMappingRepository.findByInternalMessageId(9L)).thenReturn(Optional.empty());
        when(channelMappingRepository.findByChannelId(3L)).thenReturn(Optional.of(
                SlackChannelMapping.builder().slackChannelId("C01234567").build()));
        doThrow(new SlackApiException("Slack unavailable"))
                .when(slackApiClient).postMessage(any(), any(), any());

        processor.process(1L);

        assertEquals(SlackOutboxEvent.Status.PENDING, event.getStatus());
        assertEquals(1, event.getAttempts());
        verify(outboxRepository).save(event);
    }

    @Test
    void doesNotAttemptToEditASlackAuthoredMessageThroughTheBotApi() {
        SlackOutboxEvent event = pendingEvent(SlackOutboxEvent.Action.UPDATE);
        SlackMessageMapping mapping = SlackMessageMapping.builder()
                .internalMessageId(9L)
                .internalChannelId(3L)
                .slackChannelId("C01234567")
                .slackTimestamp("123.456")
                .origin(SlackMessageMapping.Origin.SLACK)
                .build();
        when(outboxRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(event));
        when(messageMappingRepository.findByInternalMessageId(9L)).thenReturn(Optional.of(mapping));

        processor.process(1L);

        assertEquals(SlackOutboxEvent.Status.SENT, event.getStatus());
        verify(slackApiClient, never()).updateMessage(any(), any(), any());
    }

    private SlackOutboxEvent pendingEvent(SlackOutboxEvent.Action action) {
        return SlackOutboxEvent.builder()
                .id(1L)
                .messageId(9L)
                .channelId(3L)
                .action(action)
                .content("hello")
                .status(SlackOutboxEvent.Status.PENDING)
                .nextAttemptAt(LocalDateTime.now().minusSeconds(1))
                .build();
    }
}
