package com.collabHub.integration.slack;

import com.collabHub.integration.slack.repository.SlackOutboxEventRepository;
import com.collabHub.integration.slack.entity.SlackOutboxEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class SlackOutboxPoller {

    private final SlackProperties properties;
    private final SlackOutboxEventRepository outboxRepository;
    private final SlackOutboxProcessor outboxProcessor;

    @Scheduled(fixedDelayString = "${app.slack.outbox-poll-interval-ms:3000}")
    public void poll() {
        if (properties.getBotToken() == null || properties.getBotToken().isBlank()) {
            return;
        }
        outboxRepository.findReadyIds(
                        LocalDateTime.now(), SlackOutboxEvent.Status.PENDING, PageRequest.of(0, 25))
                .forEach(outboxProcessor::process);
    }
}
