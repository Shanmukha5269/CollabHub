package com.collabHub.integration.jira;

import com.collabHub.integration.jira.entity.JiraOutboxEvent;
import com.collabHub.integration.jira.repository.JiraOutboxEventRepository;
import com.collabHub.integration.jira.repository.JiraProjectMappingRepository;
import com.collabHub.issue.event.IssueChangedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class JiraOutboxEnqueuer {

    private final JiraProjectMappingRepository mappingRepository;
    private final JiraOutboxEventRepository outboxRepository;

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void enqueue(IssueChangedEvent event) {
        if (mappingRepository.findByProjectId(event.projectId()).isEmpty()) {
            return;
        }
        String syncLabel = outboxRepository.findFirstByIssueIdOrderByIdDesc(event.issueId())
                .map(JiraOutboxEvent::getSyncLabel)
                .orElseGet(JiraSyncLabel::create);
        outboxRepository.save(JiraOutboxEvent.builder()
                .issueId(event.issueId())
                .projectId(event.projectId())
                .syncLabel(syncLabel)
                .action(JiraOutboxEvent.Action.valueOf(event.action().name()))
                .title(event.title())
                .description(event.description())
                .type(event.type())
                .priority(event.priority())
                .issueStatus(event.status())
                .dueDate(event.dueDate())
                .nextAttemptAt(LocalDateTime.now())
                .build());
    }
}
