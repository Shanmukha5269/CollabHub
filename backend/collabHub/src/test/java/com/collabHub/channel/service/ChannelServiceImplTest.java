package com.collabHub.channel.service;

import com.collabHub.channel.entity.Channel;
import com.collabHub.channel.repository.ChannelRepository;
import com.collabHub.common.exception.ChannelHasMessagesException;
import com.collabHub.common.exception.UserAccessDeniedException;
import com.collabHub.integration.slack.repository.SlackChannelMappingRepository;
import com.collabHub.integration.slack.repository.SlackMessageMappingRepository;
import com.collabHub.message.repository.MessageRepository;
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

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChannelServiceImplTest {

    @Mock
    private ChannelRepository channelRepository;

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private WorkspaceRepository workspaceRepository;

    @Mock
    private WorkspaceMemberRepository workspaceMemberRepository;

    @Mock
    private SlackChannelMappingRepository slackChannelMappingRepository;

    @Mock
    private SlackMessageMappingRepository slackMessageMappingRepository;

    @InjectMocks
    private ChannelServiceImpl channelService;

    @Test
    void inactiveUserCannotListChannels() {
        User inactiveUser = User.builder().id(1L).email("inactive@example.com")
                .status(UserStatus.INACTIVE).build();
        when(userRepository.findByEmail(inactiveUser.getEmail())).thenReturn(Optional.of(inactiveUser));

        assertThrows(UserAccessDeniedException.class,
                () -> channelService.getChannelsByUser(inactiveUser.getEmail()));

        verifyNoInteractions(channelRepository, workspaceRepository, workspaceMemberRepository);
    }

    @Test
    void channelWithMessagesCannotBeDeleted() {
        User owner = User.builder().id(1L).email("owner@example.com").role(Role.USER)
                .status(UserStatus.ACTIVE).build();
        Workspace workspace = Workspace.builder().id(5L).owner(owner).suspended(false).build();
        Channel channel = Channel.builder().id(10L).workspace(workspace).creator(owner).build();
        when(userRepository.findByEmail(owner.getEmail())).thenReturn(Optional.of(owner));
        when(channelRepository.findById(channel.getId())).thenReturn(Optional.of(channel));
        when(messageRepository.countByChannelId(channel.getId())).thenReturn(1L);

        assertThrows(ChannelHasMessagesException.class,
                () -> channelService.deleteChannel(channel.getId(), owner.getEmail()));

        verify(slackChannelMappingRepository, never()).findByChannelId(channel.getId());
        verify(channelRepository, never()).delete(channel);
    }
}
