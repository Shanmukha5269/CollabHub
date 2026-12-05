package com.collabHub.sprint.service;

import com.collabHub.common.exception.WorkspaceSuspendedException;
import com.collabHub.issue.entity.Issue;
import com.collabHub.issue.entity.IssueStatus;
import com.collabHub.issue.repository.IssueRepository;
import com.collabHub.common.exception.UserAccessDeniedException;
import com.collabHub.project.entity.Project;
import com.collabHub.project.repository.ProjectRepository;
import com.collabHub.sprint.dto.CreateSprintDTO;
import com.collabHub.sprint.dto.UpdateSprintDTO;
import com.collabHub.sprint.entity.Sprint;
import com.collabHub.sprint.entity.SprintStatus;
import com.collabHub.sprint.repository.SprintRepository;
import com.collabHub.user.entity.Role;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import com.collabHub.workspace.entity.Workspace;
import com.collabHub.workspace.entity.WorkspaceMember;
import com.collabHub.workspace.repository.WorkspaceMemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SprintServiceImplTest {

    @Mock
    private SprintRepository sprintRepository;

    @Mock
    private IssueRepository issueRepository;

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private WorkspaceMemberRepository workspaceMemberRepository;

    @InjectMocks
    private SprintServiceImpl sprintService;

    private User user;
    private Project project;
    private Sprint sprint;

    @BeforeEach
    void setUp() {
        user = User.builder().id(1L).email("member@example.com").role(Role.USER)
                .status(UserStatus.ACTIVE).build();
        Workspace workspace = Workspace.builder().id(2L).owner(user).suspended(false).build();
        project = Project.builder().id(3L).name("Project").projectKey("TEST")
                .workspace(workspace).creator(user).build();
        sprint = Sprint.builder().id(4L).name("Sprint").project(project).creator(user)
                .status(SprintStatus.PLANNING).build();

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        lenient().when(workspaceMemberRepository.findByWorkspaceIdAndUserIdAndRemovedAtIsNull(2L, user.getId()))
                .thenReturn(Optional.of(WorkspaceMember.builder().build()));
    }

    @Test
    void createSprintRejectsEndDateBeforeStartDate() {
        when(projectRepository.findById(project.getId())).thenReturn(Optional.of(project));

        assertThrows(IllegalArgumentException.class,
                () -> sprintService.createSprint(project.getId(),
                        CreateSprintDTO.builder()
                                .name("Sprint")
                                .startDate(LocalDate.of(2026, 6, 10))
                                .endDate(LocalDate.of(2026, 6, 9))
                                .build(),
                        user.getEmail()));

        verify(sprintRepository, never()).save(any(Sprint.class));
    }

    @Test
    void updateSprintRejectsAnInvalidCombinedDateRange() {
        sprint.setStartDate(LocalDate.of(2026, 6, 10));
        when(sprintRepository.findById(sprint.getId())).thenReturn(Optional.of(sprint));

        assertThrows(IllegalArgumentException.class,
                () -> sprintService.updateSprint(sprint.getId(),
                        UpdateSprintDTO.builder().endDate(LocalDate.of(2026, 6, 9)).build(),
                        user.getEmail()));

        verify(sprintRepository, never()).save(any(Sprint.class));
    }

    @Test
    void cannotAddIssueToSprintInSuspendedWorkspace() {
        project.getWorkspace().setSuspended(true);
        when(sprintRepository.findById(sprint.getId())).thenReturn(Optional.of(sprint));

        assertThrows(WorkspaceSuspendedException.class,
                () -> sprintService.addIssueToSprint(sprint.getId(), 8L, user.getEmail()));

        verify(issueRepository, never()).findById(8L);
    }

    @Test
    void cannotRemoveIssueThatBelongsToAnotherSprint() {
        Sprint otherSprint = Sprint.builder().id(5L).project(project).status(SprintStatus.ACTIVE).build();
        Issue issue = Issue.builder().id(8L).project(project).sprint(otherSprint)
                .status(IssueStatus.TODO).build();
        when(sprintRepository.findById(sprint.getId())).thenReturn(Optional.of(sprint));
        when(issueRepository.findById(issue.getId())).thenReturn(Optional.of(issue));

        assertThrows(IllegalArgumentException.class,
                () -> sprintService.removeIssueFromSprint(sprint.getId(), issue.getId(), user.getEmail()));

        verify(issueRepository, never()).save(issue);
    }

    @Test
    void cannotRemoveIssueFromAnotherProject() {
        Workspace otherWorkspace = Workspace.builder().id(9L).owner(user).suspended(false).build();
        Project otherProject = Project.builder().id(8L).workspace(otherWorkspace).creator(user).build();
        Issue issue = Issue.builder().id(7L).project(otherProject).sprint(sprint)
                .status(IssueStatus.TODO).build();
        when(sprintRepository.findById(sprint.getId())).thenReturn(Optional.of(sprint));
        when(issueRepository.findById(issue.getId())).thenReturn(Optional.of(issue));

        assertThrows(IllegalArgumentException.class,
                () -> sprintService.removeIssueFromSprint(sprint.getId(), issue.getId(), user.getEmail()));

        verify(issueRepository, never()).save(issue);
    }

    @Test
    void inactiveUserCannotReadSprint() {
        user.setStatus(UserStatus.INACTIVE);

        assertThrows(UserAccessDeniedException.class,
                () -> sprintService.getSprintById(sprint.getId(), user.getEmail()));

        verify(sprintRepository, never()).findById(sprint.getId());
    }

    @Test
    void startingSprintLocksProjectBeforeCheckingExistingActiveSprint() {
        when(sprintRepository.findById(sprint.getId())).thenReturn(Optional.of(sprint));
        when(projectRepository.findByIdForUpdate(project.getId())).thenReturn(Optional.of(project));
        when(sprintRepository.existsByProjectIdAndStatus(project.getId(), SprintStatus.ACTIVE)).thenReturn(true);

        assertThrows(IllegalArgumentException.class,
                () -> sprintService.startSprint(sprint.getId(), user.getEmail()));

        verify(projectRepository).findByIdForUpdate(project.getId());
    }
}
