package com.collabHub.integration.slack;

import com.collabHub.channel.entity.Channel;
import com.collabHub.channel.repository.ChannelRepository;
import com.collabHub.common.exception.UserAccessDeniedException;
import com.collabHub.integration.slack.entity.SlackChannelMapping;
import com.collabHub.integration.slack.repository.SlackChannelMappingRepository;
import com.collabHub.integration.slack.repository.SlackMessageMappingRepository;
import com.collabHub.user.entity.Role;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import com.collabHub.workspace.entity.Workspace;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SlackChannelMappingServiceTest {

    @Mock
    private ChannelRepository channelRepository;
    @Mock
    private SlackChannelMappingRepository mappingRepository;
    @Mock
    private SlackMessageMappingRepository messageMappingRepository;
    @Mock
    private UserRepository userRepository;
    @InjectMocks
    private SlackChannelMappingService service;

    @Test
    void mapsChannelOnlyWhenCallerOwnsItsWorkspace() {
        User owner = activeUser(1L, "owner@example.com");
        Workspace workspace = Workspace.builder().id(4L).owner(owner).suspended(false).build();
        Channel channel = Channel.builder().id(7L).name("general").workspace(workspace).build();
        when(channelRepository.findById(7L)).thenReturn(Optional.of(channel));
        when(userRepository.findByEmail(owner.getEmail())).thenReturn(Optional.of(owner));
        when(mappingRepository.findBySlackChannelId("C01234567")).thenReturn(Optional.empty());
        when(mappingRepository.findByChannelId(7L)).thenReturn(Optional.empty());
        when(mappingRepository.save(any(SlackChannelMapping.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        assertEquals("C01234567", service.setMapping(7L, "C01234567", owner.getEmail()).slackChannelId());
    }

    @Test
    void rejectsNonOwnerAndDoesNotSaveMapping() {
        User owner = activeUser(1L, "owner@example.com");
        User member = activeUser(2L, "member@example.com");
        Workspace workspace = Workspace.builder().id(4L).owner(owner).suspended(false).build();
        Channel channel = Channel.builder().id(7L).name("general").workspace(workspace).build();
        when(channelRepository.findById(7L)).thenReturn(Optional.of(channel));
        when(userRepository.findByEmail(member.getEmail())).thenReturn(Optional.of(member));

        assertThrows(UserAccessDeniedException.class,
                () -> service.setMapping(7L, "C01234567", member.getEmail()));

        verify(mappingRepository, never()).save(any(SlackChannelMapping.class));
    }

    private User activeUser(Long id, String email) {
        return User.builder().id(id).email(email).name("member").password("encoded")
                .role(Role.USER).status(UserStatus.ACTIVE).build();
    }
}
