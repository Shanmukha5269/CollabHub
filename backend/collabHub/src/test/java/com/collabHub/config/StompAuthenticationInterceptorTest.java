package com.collabHub.config;

import com.collabHub.auth.security.JwtTokenProvider;
import com.collabHub.channel.entity.Channel;
import com.collabHub.channel.repository.ChannelRepository;
import com.collabHub.project.repository.ProjectRepository;
import com.collabHub.user.entity.Role;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import com.collabHub.workspace.entity.Workspace;
import com.collabHub.workspace.repository.WorkspaceMemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.HashSet;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StompAuthenticationInterceptorTest {

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ChannelRepository channelRepository;

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private WorkspaceMemberRepository workspaceMemberRepository;

    private StompAuthenticationInterceptor interceptor;
    private User user;

    @BeforeEach
    void setUp() {
        interceptor = new StompAuthenticationInterceptor(jwtTokenProvider, userRepository, channelRepository,
                projectRepository, workspaceMemberRepository);
        user = User.builder().id(1L).name("Member").email("member@example.com")
                .password("encoded").role(Role.USER).status(UserStatus.ACTIVE).build();
    }

    @Test
    void connectRequiresAValidBearerToken() {
        assertThrows(AccessDeniedException.class,
                () -> interceptor.preSend(frame(StompCommand.CONNECT, null, null), mock(MessageChannel.class)));
    }

    @Test
    void validConnectAuthenticatesTheStompSession() {
        when(jwtTokenProvider.validateToken("token")).thenReturn(true);
        when(jwtTokenProvider.getEmailFromToken("token")).thenReturn(user.getEmail());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));

        Message<?> authenticated = interceptor.preSend(
                frame(StompCommand.CONNECT, null, "Bearer token"), mock(MessageChannel.class));

        assertEquals(user.getEmail(),
                StompHeaderAccessor.getAccessor(authenticated, StompHeaderAccessor.class).getUser().getName());
    }

    @Test
    void privateChannelSubscriptionRequiresChannelAndWorkspaceMembership() {
        Workspace workspace = Workspace.builder().id(2L).name("Team").owner(user).suspended(false).build();
        Channel privateChannel = Channel.builder().id(3L).name("private").workspace(workspace)
                .creator(user).isPrivate(true).members(new HashSet<>(java.util.Set.of(user))).build();
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(channelRepository.findById(3L)).thenReturn(Optional.of(privateChannel));
        when(workspaceMemberRepository.existsByWorkspaceIdAndUserIdAndRemovedAtIsNull(2L, user.getId()))
                .thenReturn(true);
        when(channelRepository.existsByIdAndMembers_Id(3L, user.getId())).thenReturn(true);

        interceptor.preSend(frame(StompCommand.SUBSCRIBE, "/topic/channels/3/messages", null, user),
                mock(MessageChannel.class));
    }

    @Test
    void globalMessageTopicIsRejected() {
        assertThrows(AccessDeniedException.class,
                () -> interceptor.preSend(
                        frame(StompCommand.SUBSCRIBE, "/topic/messages", null, user), mock(MessageChannel.class)));
    }

    @Test
    void clientCannotPublishStompMessages() {
        assertThrows(AccessDeniedException.class,
                () -> interceptor.preSend(frame(StompCommand.SEND, "/app/messages", null, user),
                        mock(MessageChannel.class)));
    }

    private Message<byte[]> frame(StompCommand command, String destination, String authorization) {
        return frame(command, destination, authorization, null);
    }

    private Message<byte[]> frame(
            StompCommand command,
            String destination,
            String authorization,
            User principal) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        accessor.setLeaveMutable(true);
        if (destination != null) {
            accessor.setDestination(destination);
        }
        if (authorization != null) {
            accessor.setNativeHeader("Authorization", authorization);
        }
        if (principal != null) {
            accessor.setUser(new UsernamePasswordAuthenticationToken(principal.getEmail(), null));
        }
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
