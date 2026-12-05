package com.collabHub.workspace.service;

import com.collabHub.common.exception.UserAccessDeniedException;
import com.collabHub.user.entity.Role;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import com.collabHub.workspace.entity.Workspace;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkspaceServiceImplTest {

    @Mock
    private WorkspaceRepository workspaceRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private WorkspaceMemberRepository memberRepository;

    @InjectMocks
    private WorkspaceServiceImpl workspaceService;

    @Test
    void nonMemberCannotReadWorkspaceDetails() {
        User user = User.builder().id(1L).email("user@example.com").role(Role.USER)
                .status(UserStatus.ACTIVE).build();
        Workspace workspace = Workspace.builder().id(10L).name("Private").owner(user)
                .suspended(false).build();
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));
        when(memberRepository.existsByWorkspaceIdAndUserIdAndRemovedAtIsNull(workspace.getId(), user.getId()))
                .thenReturn(false);

        assertThrows(UserAccessDeniedException.class,
                () -> workspaceService.getWorkspaceById(workspace.getId(), user.getEmail()));
    }

    @Test
    void adminCanReadWorkspaceWithoutMembership() {
        User admin = User.builder().id(1L).email("admin@example.com").role(Role.ADMIN)
                .status(UserStatus.ACTIVE).build();
        Workspace workspace = Workspace.builder().id(10L).name("Private").owner(admin)
                .suspended(false).build();
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));
        when(memberRepository.findByWorkspaceIdAndRemovedAtIsNull(workspace.getId())).thenReturn(java.util.List.of());

        assertEquals(workspace.getId(),
                workspaceService.getWorkspaceById(workspace.getId(), admin.getEmail()).getId());
        verify(memberRepository).findByWorkspaceIdAndRemovedAtIsNull(workspace.getId());
    }
}
