package com.collabHub.issue.service;

import com.collabHub.common.exception.UserAccessDeniedException;
import com.collabHub.issue.dto.CreateIssueDTO;
import com.collabHub.issue.entity.Issue;
import com.collabHub.issue.entity.IssuePriority;
import com.collabHub.issue.entity.IssueStatus;
import com.collabHub.issue.entity.IssueType;
import com.collabHub.issue.repository.IssueRepository;
import com.collabHub.project.entity.Project;
import com.collabHub.project.repository.ProjectRepository;
import com.collabHub.integration.jira.repository.JiraIssueMappingRepository;
import com.collabHub.integration.jira.repository.JiraOutboxEventRepository;
import com.collabHub.user.entity.Role;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import com.collabHub.workspace.entity.Workspace;
import com.collabHub.workspace.entity.WorkspaceMember;
import com.collabHub.workspace.repository.WorkspaceMemberRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IssueServiceImplTest {

    @Mock
    private IssueRepository issueRepository;

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private WorkspaceMemberRepository workspaceMemberRepository;

    @Mock
    private org.springframework.messaging.simp.SimpMessagingTemplate messagingTemplate;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private JiraIssueMappingRepository jiraIssueMappingRepository;

    @Mock
    private JiraOutboxEventRepository jiraOutboxEventRepository;

    @Mock
    private tools.jackson.databind.ObjectMapper objectMapper;

    @InjectMocks
    private IssueServiceImpl issueService;

    @Test
    void inactiveUserCannotReadIssues() {
        User inactiveUser = User.builder().id(1L).email("inactive@example.com").role(Role.USER)
                .status(UserStatus.INACTIVE).build();
        when(userRepository.findByEmail(inactiveUser.getEmail())).thenReturn(Optional.of(inactiveUser));

        assertThrows(UserAccessDeniedException.class,
                () -> issueService.getIssueById(10L, inactiveUser.getEmail()));

        verify(issueRepository, never()).findById(10L);
    }

    @Test
    void issueCreationLocksProjectBeforeAllocatingIssueKey() {
        User reporter = User.builder().id(1L).email("reporter@example.com").role(Role.USER)
                .status(UserStatus.ACTIVE).build();
        Workspace workspace = Workspace.builder().id(3L).owner(reporter).suspended(false).build();
        Project project = Project.builder().id(4L).name("Collab Hub").projectKey("COLL")
                .workspace(workspace).creator(reporter).issueCounter(2).build();
        Issue savedIssue = Issue.builder().id(10L).issueKey("COLL-3").title("Add tests")
                .type(IssueType.TASK).priority(IssuePriority.MEDIUM).status(IssueStatus.TODO)
                .project(project).reporter(reporter).build();
        when(userRepository.findByEmail(reporter.getEmail())).thenReturn(Optional.of(reporter));
        when(projectRepository.findByIdForUpdate(project.getId())).thenReturn(Optional.of(project));
        when(workspaceMemberRepository.findByWorkspaceIdAndUserIdAndRemovedAtIsNull(
                workspace.getId(), reporter.getId())).thenReturn(Optional.of(mock(WorkspaceMember.class)));
        when(issueRepository.countByProjectId(project.getId())).thenReturn(0L);
        when(issueRepository.save(any(Issue.class))).thenReturn(savedIssue);

        assertEquals("COLL-3", issueService.createIssue(project.getId(),
                CreateIssueDTO.builder().title("Add tests").build(), reporter.getEmail()).getIssueKey());

        verify(projectRepository).findByIdForUpdate(project.getId());
        verify(projectRepository, never()).findById(project.getId());
    }

    @Test
    void removedReporterCannotDeleteIssue() {
        User reporter = User.builder().id(1L).email("reporter@example.com").role(Role.USER)
                .status(UserStatus.ACTIVE).build();
        User owner = User.builder().id(2L).email("owner@example.com").role(Role.USER)
                .status(UserStatus.ACTIVE).build();
        Workspace workspace = Workspace.builder().id(3L).owner(owner).suspended(false).build();
        Project project = Project.builder().id(4L).workspace(workspace).creator(owner).build();
        Issue issue = Issue.builder().id(10L).project(project).reporter(reporter).build();

        when(userRepository.findByEmail(reporter.getEmail())).thenReturn(Optional.of(reporter));
        when(issueRepository.findById(issue.getId())).thenReturn(Optional.of(issue));
        when(workspaceMemberRepository.findByWorkspaceIdAndUserIdAndRemovedAtIsNull(
                workspace.getId(), reporter.getId())).thenReturn(Optional.empty());

        assertThrows(UserAccessDeniedException.class,
                () -> issueService.deleteIssue(issue.getId(), reporter.getEmail()));

        verify(issueRepository, never()).delete(issue);
    }
}
