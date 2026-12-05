package com.collabHub.project.service;

import com.collabHub.common.exception.ProjectHasChildrenException;
import com.collabHub.common.exception.UserAccessDeniedException;
import com.collabHub.integration.jira.repository.JiraIssueMappingRepository;
import com.collabHub.integration.jira.repository.JiraOutboxEventRepository;
import com.collabHub.integration.jira.repository.JiraProjectMappingRepository;
import com.collabHub.issue.repository.IssueRepository;
import com.collabHub.project.dto.CreateProjectDTO;
import com.collabHub.project.entity.Project;
import com.collabHub.project.repository.ProjectRepository;
import com.collabHub.sprint.repository.SprintRepository;
import com.collabHub.user.entity.Role;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import com.collabHub.workspace.entity.Workspace;
import com.collabHub.workspace.entity.WorkspaceMember;
import com.collabHub.workspace.repository.WorkspaceMemberRepository;
import com.collabHub.workspace.repository.WorkspaceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectServiceImplTest {

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private WorkspaceRepository workspaceRepository;

    @Mock
    private WorkspaceMemberRepository workspaceMemberRepository;

    @Mock
    private JiraIssueMappingRepository jiraIssueMappingRepository;

    @Mock
    private JiraProjectMappingRepository jiraProjectMappingRepository;

    @Mock
    private JiraOutboxEventRepository jiraOutboxEventRepository;

    @Mock
    private IssueRepository issueRepository;

    @Mock
    private SprintRepository sprintRepository;

    @InjectMocks
    private ProjectServiceImpl projectService;

    @Test
    void inactiveUserCannotListProjects() {
        User inactiveUser = User.builder().id(1L).email("inactive@example.com")
                .status(UserStatus.INACTIVE).build();
        when(userRepository.findByEmail(inactiveUser.getEmail())).thenReturn(Optional.of(inactiveUser));

        assertThrows(UserAccessDeniedException.class,
                () -> projectService.getProjectsByUser(inactiveUser.getEmail()));

        verifyNoInteractions(workspaceMemberRepository, projectRepository);
    }

    @Test
    void inactiveUserCannotBeAssignedAsProjectLead() {
        User creator = User.builder().id(1L).email("creator@example.com").role(Role.USER)
                .status(UserStatus.ACTIVE).build();
        User inactiveLead = User.builder().id(2L).email("lead@example.com").role(Role.USER)
                .status(UserStatus.INACTIVE).build();
        Workspace workspace = Workspace.builder().id(5L).owner(creator).suspended(false).build();
        when(userRepository.findByEmail(creator.getEmail())).thenReturn(Optional.of(creator));
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));
        when(workspaceMemberRepository.findByWorkspaceIdAndUserIdAndRemovedAtIsNull(
                workspace.getId(), creator.getId())).thenReturn(Optional.of(mock(WorkspaceMember.class)));
        when(projectRepository.existsByProjectKey("ALPHA")).thenReturn(false);
        when(projectRepository.existsByNameAndWorkspace("Alpha", workspace)).thenReturn(false);
        when(userRepository.findById(inactiveLead.getId())).thenReturn(Optional.of(inactiveLead));

        assertThrows(UserAccessDeniedException.class,
                () -> projectService.createProject(
                        CreateProjectDTO.builder().name("Alpha").projectKey("ALPHA")
                                .workspaceId(workspace.getId()).leadId(inactiveLead.getId()).build(),
                        creator.getEmail()));

        verify(projectRepository, never()).save(org.mockito.ArgumentMatchers.any(Project.class));
    }

    @Test
    void projectKeyCannotBeReusedInAnotherWorkspace() {
        User creator = User.builder().id(1L).email("creator@example.com").role(Role.USER)
                .status(UserStatus.ACTIVE).build();
        Workspace workspace = Workspace.builder().id(5L).owner(creator).suspended(false).build();
        when(userRepository.findByEmail(creator.getEmail())).thenReturn(Optional.of(creator));
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));
        when(workspaceMemberRepository.findByWorkspaceIdAndUserIdAndRemovedAtIsNull(
                workspace.getId(), creator.getId())).thenReturn(Optional.of(mock(WorkspaceMember.class)));
        when(projectRepository.existsByProjectKey("COLL")).thenReturn(true);

        assertThrows(IllegalArgumentException.class,
                () -> projectService.createProject(
                        CreateProjectDTO.builder().name("Alpha").projectKey("COLL")
                                .workspaceId(workspace.getId()).build(),
                        creator.getEmail()));

        verify(projectRepository, never()).save(org.mockito.ArgumentMatchers.any(Project.class));
    }

    @Test
    void projectResponseReportsCurrentIssueCount() {
        User member = User.builder().id(1L).email("member@example.com").role(Role.USER)
                .status(UserStatus.ACTIVE).build();
        Workspace workspace = Workspace.builder().id(5L).owner(member).suspended(false).build();
        Project project = Project.builder().id(10L).name("Alpha").projectKey("ALPHA")
                .workspace(workspace).creator(member).issueCounter(8).build();
        when(userRepository.findByEmail(member.getEmail())).thenReturn(Optional.of(member));
        when(projectRepository.findById(project.getId())).thenReturn(Optional.of(project));
        when(workspaceMemberRepository.findByWorkspaceIdAndUserIdAndRemovedAtIsNull(
                workspace.getId(), member.getId())).thenReturn(Optional.of(mock(WorkspaceMember.class)));
        when(issueRepository.countByProjectId(project.getId())).thenReturn(3L);

        assertEquals(3, projectService.getProjectById(project.getId(), member.getEmail()).getIssueCount());
    }

    @Test
    void projectWithIssuesCannotBeDeleted() {
        Project project = projectOwnedByActiveUser();
        when(userRepository.findByEmail(project.getCreator().getEmail()))
                .thenReturn(Optional.of(project.getCreator()));
        when(projectRepository.findById(project.getId())).thenReturn(Optional.of(project));
        when(issueRepository.countByProjectId(project.getId())).thenReturn(1L);

        assertThrows(ProjectHasChildrenException.class,
                () -> projectService.deleteProject(project.getId(), project.getCreator().getEmail()));

        verifyNoInteractions(jiraIssueMappingRepository, jiraProjectMappingRepository, jiraOutboxEventRepository);
        verify(projectRepository, never()).delete(project);
    }

    @Test
    void projectWithSprintsCannotBeDeleted() {
        Project project = projectOwnedByActiveUser();
        when(userRepository.findByEmail(project.getCreator().getEmail()))
                .thenReturn(Optional.of(project.getCreator()));
        when(projectRepository.findById(project.getId())).thenReturn(Optional.of(project));
        when(issueRepository.countByProjectId(project.getId())).thenReturn(0L);
        when(sprintRepository.existsByProjectId(project.getId())).thenReturn(true);

        assertThrows(ProjectHasChildrenException.class,
                () -> projectService.deleteProject(project.getId(), project.getCreator().getEmail()));

        verifyNoInteractions(jiraIssueMappingRepository, jiraProjectMappingRepository, jiraOutboxEventRepository);
        verify(projectRepository, never()).delete(project);
    }

    private Project projectOwnedByActiveUser() {
        User owner = User.builder().id(1L).email("owner@example.com").role(Role.USER)
                .status(UserStatus.ACTIVE).build();
        Workspace workspace = Workspace.builder().id(5L).owner(owner).suspended(false).build();
        return Project.builder().id(10L).workspace(workspace).creator(owner).build();
    }
}
