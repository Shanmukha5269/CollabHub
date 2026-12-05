package com.collabHub.channel.service;

import com.collabHub.channel.dto.AddMemberDTO;
import com.collabHub.channel.entity.Channel;
import com.collabHub.channel.repository.ChannelRepository;
import com.collabHub.common.exception.UserAccessDeniedException;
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

import java.util.HashSet;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChannelMemberServiceImplTest {

    @Mock
    private ChannelRepository channelRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private WorkspaceMemberRepository workspaceMemberRepository;

    @InjectMocks
    private ChannelMemberServiceImpl channelMemberService;

    @Test
    void inactiveUserCannotReadChannelMembers() {
        User inactiveUser = User.builder().id(1L).email("inactive@example.com")
                .status(UserStatus.INACTIVE).build();
        when(userRepository.findByEmail(inactiveUser.getEmail())).thenReturn(Optional.of(inactiveUser));

        assertThrows(UserAccessDeniedException.class,
                () -> channelMemberService.getChannelMembers(10L, inactiveUser.getEmail()));

        verifyNoInteractions(channelRepository, workspaceMemberRepository);
    }

    @Test
    void inactiveUserCannotBeAddedToChannel() {
        User owner = User.builder().id(1L).email("owner@example.com").role(Role.USER)
                .status(UserStatus.ACTIVE).build();
        User inactiveUser = User.builder().id(2L).email("inactive@example.com").role(Role.USER)
                .status(UserStatus.INACTIVE).build();
        Workspace workspace = Workspace.builder().id(5L).owner(owner).suspended(false).build();
        Channel channel = Channel.builder().id(10L).workspace(workspace).creator(owner)
                .members(new HashSet<>()).build();
        when(userRepository.findByEmail(owner.getEmail())).thenReturn(Optional.of(owner));
        when(channelRepository.findById(channel.getId())).thenReturn(Optional.of(channel));
        when(userRepository.findById(inactiveUser.getId())).thenReturn(Optional.of(inactiveUser));

        assertThrows(UserAccessDeniedException.class,
                () -> channelMemberService.addMemberToChannel(channel.getId(),
                        AddMemberDTO.builder().userId(inactiveUser.getId()).build(), owner.getEmail()));

        verifyNoInteractions(workspaceMemberRepository);
        verify(channelRepository, never()).save(channel);
    }
}
