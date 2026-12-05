package com.collabHub.integration.slack;

import com.collabHub.integration.slack.entity.SlackOutboxEvent;
import com.collabHub.integration.slack.repository.SlackChannelMappingRepository;
import com.collabHub.integration.slack.repository.SlackOutboxEventRepository;
import com.collabHub.message.event.MessageChangedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class SlackOutboxEnqueuer {

    private final SlackChannelMappingRepository channelMappingRepository;
    private final SlackOutboxEventRepository outboxRepository;

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void enqueue(MessageChangedEvent event) {
        if (channelMappingRepository.findByChannelId(event.channelId()).isEmpty()) {
            return;
        }
        outboxRepository.save(SlackOutboxEvent.builder()
                .messageId(event.messageId())
                .channelId(event.channelId())
                .action(SlackOutboxEvent.Action.valueOf(event.action().name()))
                .content(event.content())
                .nextAttemptAt(LocalDateTime.now())
                .build());
    }
}
