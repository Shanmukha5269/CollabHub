package com.collabHub.integration.jira;

import com.collabHub.integration.jira.entity.JiraOutboxEvent;
import com.collabHub.integration.jira.repository.JiraOutboxEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class JiraOutboxPoller {

    private final JiraProperties properties;
    private final JiraOutboxEventRepository outboxRepository;
    private final JiraOutboxProcessor processor;

    @Scheduled(fixedDelayString = "${app.jira.outbox-poll-interval-ms:3000}")
    public void poll() {
        if (!properties.hasApiCredentials()) {
            return;
        }
        for (Long eventId : outboxRepository.findReadyIds(
                LocalDateTime.now(), JiraOutboxEvent.Status.PENDING, PageRequest.of(0, 20))) {
            processor.process(eventId);
        }
    }
}
