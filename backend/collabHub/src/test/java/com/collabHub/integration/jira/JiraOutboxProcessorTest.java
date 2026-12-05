package com.collabHub.integration.jira;

import com.collabHub.integration.jira.entity.JiraIssueMapping;
import com.collabHub.integration.jira.entity.JiraOutboxEvent;
import com.collabHub.integration.jira.entity.JiraProjectMapping;
import com.collabHub.integration.jira.repository.JiraIssueMappingRepository;
import com.collabHub.integration.jira.repository.JiraOutboxEventRepository;
import com.collabHub.integration.jira.repository.JiraProjectMappingRepository;
import com.collabHub.issue.entity.IssueStatus;
import com.collabHub.issue.repository.IssueRepository;
import com.collabHub.project.entity.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;

@ExtendWith(MockitoExtension.class)
class JiraOutboxProcessorTest {

    @Mock
    private JiraRestClient jiraRestClient;
    @Mock
    private JiraProjectMappingRepository projectMappingRepository;
    @Mock
    private JiraIssueMappingRepository issueMappingRepository;
    @Mock
    private JiraOutboxEventRepository outboxRepository;
    @Mock
    private IssueRepository issueRepository;

    @InjectMocks
    private JiraOutboxProcessor processor;

    private JiraOutboxEvent event;
    private JiraProjectMapping projectMapping;

    @BeforeEach
    void setUp() {
        event = JiraOutboxEvent.builder().id(1L).issueId(8L).projectId(3L)
                .syncLabel(JiraSyncLabel.PREFIX + "token-8")
                .action(JiraOutboxEvent.Action.STATUS).issueStatus(IssueStatus.IN_PROGRESS)
                .nextAttemptAt(LocalDateTime.now().minusSeconds(1)).build();
        EnumMap<IssueStatus, String> statuses = new EnumMap<>(IssueStatus.class);
        statuses.put(IssueStatus.TODO, "Open");
        statuses.put(IssueStatus.IN_PROGRESS, "In Progress");
        statuses.put(IssueStatus.IN_REVIEW, "Review");
        statuses.put(IssueStatus.DONE, "Done");
        projectMapping = JiraProjectMapping.builder().id(4L)
                .project(Project.builder().id(3L).build())
                .jiraProjectKey("PLAT").statusMappings(statuses).build();
        when(outboxRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(event));
        when(projectMappingRepository.findByProjectId(3L)).thenReturn(Optional.of(projectMapping));
    }

    @Test
    void sendsStatusOnlyForLinkedIssue() {
        JiraIssueMapping issueMapping = JiraIssueMapping.builder().jiraIssueId("100")
                .jiraIssueKey("PLAT-1").build();
        when(issueMappingRepository.findByIssueId(8L)).thenReturn(Optional.of(issueMapping));

        processor.process(1L);

        verify(jiraRestClient).transitionIssue("PLAT-1", IssueStatus.IN_PROGRESS,
                projectMapping.getStatusMappings());
        assertEquals(JiraOutboxEvent.Status.SENT, event.getStatus());
    }

    @Test
    void retainsFailedEventForRetry() {
        event.setAction(JiraOutboxEvent.Action.CREATE);
        when(issueMappingRepository.findByIssueId(8L)).thenReturn(Optional.empty());
        doThrow(new JiraApiException("Jira is unavailable"))
                .when(jiraRestClient).findIssueBySyncLabel("PLAT", JiraSyncLabel.PREFIX + "token-8");

        processor.process(1L);

        assertEquals(JiraOutboxEvent.Status.PENDING, event.getStatus());
        assertEquals(1, event.getAttempts());
        verify(outboxRepository).save(event);
    }
}
