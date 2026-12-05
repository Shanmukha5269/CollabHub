package com.collabHub.workspace.service;

import com.collabHub.common.exception.WorkspaceSuspendedException;
import com.collabHub.user.entity.Role;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import com.collabHub.workspace.dto.AddWorkspaceMemberDTO;
import com.collabHub.workspace.entity.Workspace;
import com.collabHub.workspace.repository.WorkspaceMemberRepository;
import com.collabHub.workspace.repository.WorkspaceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkspaceMemberServiceImplTest {

    @Mock
    private WorkspaceMemberRepository memberRepository;

    @Mock
    private WorkspaceRepository workspaceRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private WorkspaceMemberServiceImpl memberService;

    @Test
    void cannotAddMemberToSuspendedWorkspace() {
        User owner = User.builder().id(1L).email("owner@example.com").role(Role.USER)
                .status(UserStatus.ACTIVE).build();
        Workspace workspace = Workspace.builder().id(10L).owner(owner).suspended(true).build();
        when(userRepository.findByEmail(owner.getEmail())).thenReturn(Optional.of(owner));
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));

        assertThrows(WorkspaceSuspendedException.class,
                () -> memberService.addMember(workspace.getId(),
                        AddWorkspaceMemberDTO.builder().userId(2L).role("MEMBER").build(),
                        owner.getEmail()));
    }

    @Test
    void cannotGrantOwnerRoleThroughMemberAddition() {
        User owner = User.builder().id(1L).email("owner@example.com").role(Role.USER)
                .status(UserStatus.ACTIVE).build();
        User newMember = User.builder().id(2L).email("member@example.com").role(Role.USER)
                .status(UserStatus.ACTIVE).build();
        Workspace workspace = Workspace.builder().id(10L).owner(owner).suspended(false).build();
        when(userRepository.findByEmail(owner.getEmail())).thenReturn(Optional.of(owner));
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));
        when(userRepository.findById(newMember.getId())).thenReturn(Optional.of(newMember));

        assertThrows(IllegalArgumentException.class,
                () -> memberService.addMember(workspace.getId(),
                        AddWorkspaceMemberDTO.builder().userId(newMember.getId()).role("OWNER").build(),
                        owner.getEmail()));
    }
}
