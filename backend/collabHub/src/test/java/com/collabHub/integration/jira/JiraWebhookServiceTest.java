package com.collabHub.integration.jira;

import com.collabHub.integration.jira.entity.JiraIssueMapping;
import com.collabHub.integration.jira.entity.JiraOutboxEvent;
import com.collabHub.integration.jira.entity.JiraProjectMapping;
import com.collabHub.integration.jira.repository.JiraEventReceiptRepository;
import com.collabHub.integration.jira.repository.JiraIssueMappingRepository;
import com.collabHub.integration.jira.repository.JiraOutboxEventRepository;
import com.collabHub.integration.jira.repository.JiraProjectMappingRepository;
import com.collabHub.issue.dto.IssueImportData;
import com.collabHub.issue.dto.IssueResponseDTO;
import com.collabHub.issue.entity.Issue;
import com.collabHub.issue.entity.IssueStatus;
import com.collabHub.issue.repository.IssueRepository;
import com.collabHub.issue.service.IssueService;
import com.collabHub.project.entity.Project;
import com.collabHub.user.entity.Role;
import com.collabHub.user.entity.User;
import com.collabHub.workspace.entity.Workspace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

import java.util.EnumMap;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JiraWebhookServiceTest {

    @Mock
    private JiraProjectMappingRepository projectMappingRepository;
    @Mock
    private JiraIssueMappingRepository issueMappingRepository;
    @Mock
    private JiraEventReceiptRepository eventReceiptRepository;
    @Mock
    private JiraOutboxEventRepository outboxRepository;
    @Mock
    private IssueRepository issueRepository;
    @Mock
    private IssueService issueService;

    private JiraWebhookService service;
    private JiraProjectMapping projectMapping;

    @BeforeEach
    void setUp() {
        JiraProperties properties = new JiraProperties();
        properties.setIntegrationUserEmail("integration@example.com");
        service = new JiraWebhookService(JsonMapper.builder().build(), properties,
                projectMappingRepository, issueMappingRepository, eventReceiptRepository,
                outboxRepository, issueRepository, issueService);

        User owner = User.builder().id(1L).email("owner@example.com").role(Role.USER).build();
        Workspace workspace = Workspace.builder().id(2L).owner(owner).suspended(false).build();
        Project project = Project.builder().id(3L).name("Platform").workspace(workspace).build();
        EnumMap<IssueStatus, String> statuses = new EnumMap<>(IssueStatus.class);
        statuses.put(IssueStatus.TODO, "Open");
        statuses.put(IssueStatus.IN_PROGRESS, "In Progress");
        statuses.put(IssueStatus.IN_REVIEW, "In Review");
        statuses.put(IssueStatus.DONE, "Done");
        projectMapping = JiraProjectMapping.builder().id(4L).project(project)
                .jiraProjectKey("PLAT").statusMappings(statuses).build();
    }

    @Test
    void importsJiraIssueAndConvertsAdfDescription() {
        when(eventReceiptRepository.existsById("event-1")).thenReturn(false);
        when(projectMappingRepository.findByJiraProjectKey("PLAT")).thenReturn(Optional.of(projectMapping));
        when(issueMappingRepository.findByJiraIssueId("10001")).thenReturn(Optional.empty());
        when(issueMappingRepository.findByJiraIssueKey("PLAT-1")).thenReturn(Optional.empty());
        when(issueService.importExternalIssue(eq(3L), any(IssueImportData.class), eq("integration@example.com")))
                .thenReturn(IssueResponseDTO.builder().id(9L).build());
        Issue issue = Issue.builder().id(9L).project(projectMapping.getProject()).build();
        when(issueRepository.getReferenceById(9L)).thenReturn(issue);

        service.processVerifiedRequest("event-1", payload());

        ArgumentCaptor<IssueImportData> data = ArgumentCaptor.forClass(IssueImportData.class);
        verify(issueService).importExternalIssue(eq(3L), data.capture(), eq("integration@example.com"));
        assertEquals("First line\nSecond line", data.getValue().description());
        assertEquals(IssueStatus.TODO, data.getValue().status());
        assertEquals(com.collabHub.issue.entity.IssuePriority.HIGH, data.getValue().priority());
        assertEquals(java.time.LocalDate.of(2026, 12, 31), data.getValue().dueDate());
        verify(issueMappingRepository).save(any(JiraIssueMapping.class));
    }

    @Test
    void ignoresPreviouslyProcessedWebhookIdentifier() {
        when(eventReceiptRepository.existsById("event-1")).thenReturn(true);

        service.processVerifiedRequest("event-1", payload());

        verify(issueService, never()).importExternalIssue(
                eq(3L), any(IssueImportData.class), eq("integration@example.com"));
    }

    @Test
    void linksCollabHubCreatedIssueInsteadOfImportingAnotherIssue() {
        when(eventReceiptRepository.existsById("event-1")).thenReturn(false);
        when(projectMappingRepository.findByJiraProjectKey("PLAT")).thenReturn(Optional.of(projectMapping));
        when(issueMappingRepository.findByJiraIssueId("10001")).thenReturn(Optional.empty());
        when(issueMappingRepository.findByJiraIssueKey("PLAT-1")).thenReturn(Optional.empty());
        Issue issue = Issue.builder().id(9L).project(projectMapping.getProject()).build();
        when(issueRepository.findById(9L)).thenReturn(Optional.of(issue));
        when(issueMappingRepository.findByIssueId(9L)).thenReturn(Optional.empty());
        when(outboxRepository.findFirstBySyncLabelOrderByIdDesc(JiraSyncLabel.PREFIX + "token-9"))
                .thenReturn(Optional.of(JiraOutboxEvent.builder().issueId(9L).projectId(3L).build()));
        when(issueMappingRepository.save(any(JiraIssueMapping.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.processVerifiedRequest("event-1", payloadWithSyncLabel());

        verify(issueService, never()).importExternalIssue(
                eq(3L), any(IssueImportData.class), eq("integration@example.com"));
        verify(issueService).updateExternalIssue(eq(9L), eq(3L),
                any(IssueImportData.class), eq("integration@example.com"));
    }

    private String payload() {
        return """
                {
                  "webhookEvent": "jira:issue_created",
                  "issue": {
                    "id": "10001",
                    "key": "PLAT-1",
                    "fields": {
                      "project": {"key": "PLAT"},
                      "summary": "Example",
                      "issuetype": {"name": "Task"},
                      "priority": {"name": "High"},
                      "status": {"name": "Open"},
                      "duedate": "2026-12-31",
                      "description": {
                        "type": "doc",
                        "version": 1,
                        "content": [
                          {"type": "paragraph", "content": [{"type": "text", "text": "First line"}]},
                          {"type": "paragraph", "content": [{"type": "text", "text": "Second line"}]}
                        ]
                      }
                    }
                  }
                }
                """;
    }

    private String payloadWithSyncLabel() {
        return payload().replace("\"summary\": \"Example\",",
                "\"summary\": \"Example\", \"labels\": [\"" + JiraSyncLabel.PREFIX + "token-9\"],");
    }
}
