package com.collabHub.integration.jira;

import com.collabHub.integration.jira.entity.JiraIssueMapping;
import com.collabHub.integration.jira.entity.JiraOutboxEvent;
import com.collabHub.integration.jira.entity.JiraProjectMapping;
import com.collabHub.integration.jira.repository.JiraIssueMappingRepository;
import com.collabHub.integration.jira.repository.JiraOutboxEventRepository;
import com.collabHub.integration.jira.repository.JiraProjectMappingRepository;
import com.collabHub.issue.entity.Issue;
import com.collabHub.issue.repository.IssueRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class JiraOutboxProcessor {

    private static final int MAX_ATTEMPTS = 10;

    private final JiraRestClient jiraRestClient;
    private final JiraProjectMappingRepository projectMappingRepository;
    private final JiraIssueMappingRepository issueMappingRepository;
    private final JiraOutboxEventRepository outboxRepository;
    private final IssueRepository issueRepository;

    @Transactional
    public void process(Long eventId) {
        JiraOutboxEvent event = outboxRepository.findByIdForUpdate(eventId).orElse(null);
        if (event == null || event.getStatus() != JiraOutboxEvent.Status.PENDING
                || event.getNextAttemptAt().isAfter(LocalDateTime.now())) {
            return;
        }

        try {
            JiraProjectMapping projectMapping = projectMappingRepository.findByProjectId(event.getProjectId())
                    .orElse(null);
            if (projectMapping != null) {
                processEvent(event, projectMapping);
            }
            event.setStatus(JiraOutboxEvent.Status.SENT);
            event.setLastError(null);
        } catch (JiraApiException exception) {
            event.setAttempts(event.getAttempts() + 1);
            event.setLastError(truncate(exception.getMessage(), 1000));
            if (event.getAttempts() >= MAX_ATTEMPTS) {
                event.setStatus(JiraOutboxEvent.Status.DEAD);
            } else {
                long delaySeconds = Math.min(3600, 1L << Math.min(event.getAttempts(), 11));
                event.setNextAttemptAt(LocalDateTime.now().plusSeconds(delaySeconds));
            }
            log.error("Jira sync failed for outbox event {} (attempt {})",
                    eventId, event.getAttempts(), exception);
        }
        outboxRepository.save(event);
    }

    private void processEvent(JiraOutboxEvent event, JiraProjectMapping projectMapping) {
        JiraIssueMapping issueMapping = issueMappingRepository.findByIssueId(event.getIssueId()).orElse(null);
        if (event.getAction() == JiraOutboxEvent.Action.CREATE && issueMapping != null) {
            return;
        }
        if (issueMapping == null) {
            issueMapping = createIssueMapping(event, projectMapping);
        } else if (event.getAction() == JiraOutboxEvent.Action.STATUS) {
            jiraRestClient.transitionIssue(issueMapping.getJiraIssueKey(),
                    event.getIssueStatus(), projectMapping.getStatusMappings());
            return;
        } else {
            Issue issue = issueFromEvent(event);
            jiraRestClient.updateIssue(issue,
                    new JiraRestClient.JiraIssueReference(
                            issueMapping.getJiraIssueId(), issueMapping.getJiraIssueKey()));
        }
        if (event.getAction() == JiraOutboxEvent.Action.CREATE
                || event.getAction() == JiraOutboxEvent.Action.STATUS) {
            jiraRestClient.transitionIssue(issueMapping.getJiraIssueKey(),
                    event.getIssueStatus(), projectMapping.getStatusMappings());
        }
    }

    private JiraIssueMapping createIssueMapping(JiraOutboxEvent event, JiraProjectMapping projectMapping) {
        Issue issue = issueFromEvent(event);
        String syncLabel = event.getSyncLabel();
        JiraRestClient.JiraIssueReference reference = jiraRestClient
                .findIssueBySyncLabel(projectMapping.getJiraProjectKey(), syncLabel);
        if (reference == null) {
            reference = jiraRestClient.createIssue(issue, projectMapping, syncLabel);
        }
        return issueMappingRepository.save(JiraIssueMapping.builder()
                .issue(issueRepository.getReferenceById(event.getIssueId()))
                .jiraIssueId(reference.id())
                .jiraIssueKey(reference.key())
                .build());
    }

    private Issue issueFromEvent(JiraOutboxEvent event) {
        return Issue.builder()
                .id(event.getIssueId())
                .title(event.getTitle())
                .description(event.getDescription())
                .type(event.getType())
                .priority(event.getPriority())
                .status(event.getIssueStatus())
                .dueDate(event.getDueDate())
                .build();
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
