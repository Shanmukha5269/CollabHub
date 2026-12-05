package com.collabHub.message.service;

import com.collabHub.channel.entity.Channel;
import com.collabHub.channel.repository.ChannelRepository;
import com.collabHub.common.exception.MessageNotFoundException;
import com.collabHub.common.exception.UserAccessDeniedException;
import com.collabHub.message.dto.CreateMessageDTO;
import com.collabHub.message.entity.Message;
import com.collabHub.message.entity.MessageReaction;
import com.collabHub.message.event.MessageChangedEvent;
import com.collabHub.message.repository.MessageReactionRepository;
import com.collabHub.message.repository.MessageRepository;
import com.collabHub.user.entity.Role;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import com.collabHub.workspace.entity.Workspace;
import com.collabHub.workspace.repository.WorkspaceMemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.HashSet;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MessageServiceImplTest {

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private MessageReactionRepository messageReactionRepository;

    @Mock
    private ChannelRepository channelRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private WorkspaceMemberRepository workspaceMemberRepository;

    @Mock
    private org.springframework.messaging.simp.SimpMessagingTemplate messagingTemplate;

    @Mock
    private tools.jackson.databind.ObjectMapper objectMapper;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private MessageServiceImpl messageService;

    private User user;
    private Message message;

    @BeforeEach
    void setUp() {
        user = User.builder().id(1L).name("Member").email("member@example.com")
                .password("encoded").role(Role.USER).status(UserStatus.ACTIVE).build();
        Workspace workspace = Workspace.builder().id(2L).name("Team").owner(user)
                .suspended(false).build();
        Channel channel = Channel.builder().id(3L).name("private").workspace(workspace)
                .creator(user).isPrivate(true).members(new HashSet<>(java.util.Set.of(user))).build();
        message = Message.builder().id(4L).content("Hello").channel(channel).sender(user).build();
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
    }

    @Test
    void rejectsPrivateMessageReactionFromNonMember() {
        message.getChannel().getMembers().clear();
        when(messageRepository.findByIdForUpdate(message.getId())).thenReturn(Optional.of(message));
        when(workspaceMemberRepository.findByWorkspaceIdAndUserIdAndRemovedAtIsNull(2L, user.getId()))
                .thenReturn(Optional.empty());

        assertThrows(UserAccessDeniedException.class,
                () -> messageService.addReaction(3L, message.getId(), ":+1:", user.getEmail()));

        verify(messageReactionRepository, never()).save(any(MessageReaction.class));
    }

    @Test
    void reactionIsAddedOnlyOncePerUserAndEmoji() {
        when(messageRepository.findByIdForUpdate(message.getId())).thenReturn(Optional.of(message));
        when(workspaceMemberRepository.findByWorkspaceIdAndUserIdAndRemovedAtIsNull(2L, user.getId()))
                .thenReturn(Optional.of(com.collabHub.workspace.entity.WorkspaceMember.builder().build()));
        when(messageReactionRepository.findByMessageIdAndUserIdAndEmoji(message.getId(), user.getId(), ":+1:"))
                .thenReturn(Optional.empty(), Optional.of(MessageReaction.builder().build()));
        when(messageRepository.save(message)).thenReturn(message);

        assertEquals(1, messageService.addReaction(3L, message.getId(), ":+1:", user.getEmail())
                .getReactions().get(":+1:"));
        assertEquals(1, messageService.addReaction(3L, message.getId(), ":+1:", user.getEmail())
                .getReactions().get(":+1:"));

        verify(messageReactionRepository).save(any(MessageReaction.class));
    }

    @Test
    void reactionRemovalOnlyChangesTheAuthenticatedUsersReaction() {
        message.getReactions().put(":+1:", 2);
        MessageReaction reaction = MessageReaction.builder().message(message).user(user).emoji(":+1:").build();
        when(messageRepository.findByIdForUpdate(message.getId())).thenReturn(Optional.of(message));
        when(workspaceMemberRepository.findByWorkspaceIdAndUserIdAndRemovedAtIsNull(2L, user.getId()))
                .thenReturn(Optional.of(com.collabHub.workspace.entity.WorkspaceMember.builder().build()));
        when(messageReactionRepository.findByMessageIdAndUserIdAndEmoji(message.getId(), user.getId(), ":+1:"))
                .thenReturn(Optional.of(reaction));
        when(messageRepository.save(message)).thenReturn(message);

        assertEquals(1, messageService.removeReaction(3L, message.getId(), ":+1:", user.getEmail())
                .getReactions().get(":+1:"));

        verify(messageReactionRepository).delete(reaction);
    }

    @Test
    void nestedMessageRouteCannotAddressMessageFromAnotherChannel() {
        when(messageRepository.findById(message.getId())).thenReturn(Optional.of(message));

        assertThrows(MessageNotFoundException.class,
                () -> messageService.getMessageById(99L, message.getId(), user.getEmail()));
    }

    @Test
    void slackImportedMessageRequiresWorkspaceMembership() {
        when(channelRepository.findById(3L)).thenReturn(Optional.of(message.getChannel()));
        when(workspaceMemberRepository.findByWorkspaceIdAndUserIdAndRemovedAtIsNull(2L, user.getId()))
                .thenReturn(Optional.empty());

        assertThrows(UserAccessDeniedException.class,
                () -> messageService.importSlackMessage(3L, "from Slack", user.getEmail()));

        verify(messageRepository, never()).save(any(Message.class));
    }

    @Test
    void normalMessageCreationPublishesAnIntegrationEventAfterPersistence() {
        when(channelRepository.findById(3L)).thenReturn(Optional.of(message.getChannel()));
        when(workspaceMemberRepository.findByWorkspaceIdAndUserIdAndRemovedAtIsNull(2L, user.getId()))
                .thenReturn(Optional.of(com.collabHub.workspace.entity.WorkspaceMember.builder().build()));
        when(messageRepository.save(any(Message.class))).thenAnswer(invocation -> {
            Message saved = invocation.getArgument(0);
            saved.setId(12L);
            return saved;
        });

        messageService.sendMessage(3L, CreateMessageDTO.builder().content("new message").build(), user.getEmail());

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        MessageChangedEvent event = assertInstanceOf(MessageChangedEvent.class, eventCaptor.getValue());
        assertEquals(12L, event.messageId());
        assertEquals(MessageChangedEvent.Action.CREATE, event.action());
    }
}
