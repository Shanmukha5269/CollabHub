package com.collabHub.integration.jira;

import com.collabHub.common.exception.UserAccessDeniedException;
import com.collabHub.integration.jira.entity.JiraProjectMapping;
import com.collabHub.integration.jira.repository.JiraIssueMappingRepository;
import com.collabHub.integration.jira.repository.JiraOutboxEventRepository;
import com.collabHub.integration.jira.repository.JiraProjectMappingRepository;
import com.collabHub.issue.entity.Issue;
import com.collabHub.issue.entity.IssuePriority;
import com.collabHub.issue.entity.IssueStatus;
import com.collabHub.issue.entity.IssueType;
import com.collabHub.issue.repository.IssueRepository;
import com.collabHub.project.entity.Project;
import com.collabHub.project.repository.ProjectRepository;
import com.collabHub.user.entity.Role;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import com.collabHub.workspace.entity.Workspace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JiraProjectMappingServiceTest {

    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private JiraProjectMappingRepository mappingRepository;
    @Mock
    private JiraIssueMappingRepository issueMappingRepository;
    @Mock
    private JiraOutboxEventRepository outboxRepository;
    @Mock
    private IssueRepository issueRepository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private JiraProjectMappingService service;

    private User owner;
    private Project project;

    @BeforeEach
    void setUp() {
        owner = User.builder().id(1L).email("owner@example.com").role(Role.USER)
                .status(UserStatus.ACTIVE).build();
        Workspace workspace = Workspace.builder().id(2L).owner(owner).suspended(false).build();
        project = Project.builder().id(3L).name("Platform").workspace(workspace).build();
        when(projectRepository.findById(3L)).thenReturn(Optional.of(project));
    }

    @Test
    void mapsProjectAndQueuesExistingIssuesForInitialSync() {
        when(userRepository.findByEmail(owner.getEmail())).thenReturn(Optional.of(owner));
        when(mappingRepository.findByJiraProjectKey("PLAT")).thenReturn(Optional.empty());
        when(mappingRepository.findByProjectId(3L)).thenReturn(Optional.empty());
        when(mappingRepository.save(any(JiraProjectMapping.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        Issue existing = Issue.builder().id(9L).title("Existing").type(IssueType.TASK)
                .priority(IssuePriority.MEDIUM).status(IssueStatus.TODO).project(project).build();
        when(issueRepository.findAllByProjectId(3L)).thenReturn(List.of(existing));

        var response = service.setMapping(3L, request(), owner.getEmail());

        assertEquals("PLAT", response.getJiraProjectKey());
        assertEquals("Open", response.getStatuses().getTodo());
        verify(outboxRepository).saveAll(anyList());
    }

    @Test
    void rejectsNonOwnerAndDoesNotSaveMapping() {
        User member = User.builder().id(4L).email("member@example.com").role(Role.USER)
                .status(UserStatus.ACTIVE).build();
        when(userRepository.findByEmail(member.getEmail())).thenReturn(Optional.of(member));

        assertThrows(UserAccessDeniedException.class,
                () -> service.setMapping(3L, request(), member.getEmail()));

        verify(mappingRepository, never()).save(any(JiraProjectMapping.class));
    }

    @Test
    void rejectsDuplicateJiraStatusNames() {
        when(userRepository.findByEmail(owner.getEmail())).thenReturn(Optional.of(owner));
        var request = request();
        request.getStatuses().setInProgress("Open");

        assertThrows(IllegalArgumentException.class,
                () -> service.setMapping(3L, request, owner.getEmail()));

        verify(mappingRepository, never()).save(any(JiraProjectMapping.class));
    }

    private com.collabHub.integration.jira.dto.JiraProjectMappingRequest request() {
        var request = new com.collabHub.integration.jira.dto.JiraProjectMappingRequest();
        request.setJiraProjectKey("plat");
        var statuses = new com.collabHub.integration.jira.dto.JiraStatusMappings();
        statuses.setTodo("Open");
        statuses.setInProgress("In Progress");
        statuses.setInReview("In Review");
        statuses.setDone("Done");
        request.setStatuses(statuses);
        return request;
    }
}
