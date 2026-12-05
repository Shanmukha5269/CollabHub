package com.collabHub.issue.service;

import com.collabHub.common.exception.UserAccessDeniedException;
import com.collabHub.issue.entity.Issue;
import com.collabHub.issue.repository.IssueRepository;
import com.collabHub.project.entity.Project;
import com.collabHub.project.repository.ProjectRepository;
import com.collabHub.user.entity.Role;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import com.collabHub.workspace.entity.Workspace;
import com.collabHub.workspace.repository.WorkspaceMemberRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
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
