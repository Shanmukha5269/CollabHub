package com.collabHub.message.service;

import com.collabHub.message.dto.CreateMessageDTO;
import com.collabHub.message.dto.MessageResponseDTO;
import com.collabHub.message.dto.UpdateMessageDTO;
import com.collabHub.channel.entity.Channel;
import com.collabHub.message.entity.Message;
import com.collabHub.message.entity.MessageReaction;
import com.collabHub.channel.repository.ChannelRepository;
import com.collabHub.message.repository.MessageRepository;
import com.collabHub.message.repository.MessageReactionRepository;
import com.collabHub.message.event.MessageChangedEvent;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.context.ApplicationEventPublisher;
import com.collabHub.common.exception.*;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import com.collabHub.workspace.entity.Workspace;
import com.collabHub.workspace.repository.WorkspaceMemberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.ObjectMapper;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class MessageServiceImpl implements MessageService {

    private final MessageRepository messageRepository;
    private final MessageReactionRepository messageReactionRepository;
    private final ChannelRepository channelRepository;
    private final UserRepository userRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public MessageResponseDTO sendMessage(Long channelId, CreateMessageDTO createMessageDTO, String senderEmail) {
        log.info("Sending message to channel: {} by user: {}", channelId, senderEmail);

        // 1. Find and validate the sender
        User sender = userRepository.findByEmail(senderEmail)
                .orElseThrow(() -> new UserNotFoundException("User not found with email: " + senderEmail));

        requireActiveUser(sender);

        // 2. Find and validate the channel
        Channel channel = channelRepository.findById(channelId)
                .orElseThrow(() -> new ChannelNotFoundException("Channel not found with ID: " + channelId));

        // 3. Check if workspace is suspended
        if (channel.getWorkspace().getSuspended()) {
            throw new WorkspaceSuspendedException("Cannot send messages in a suspended workspace");
        }

        // 4. Check membership
        requireChannelAccess(channel, sender);

        // 5. Create and save the message
        // relatedIssueKey is stored as-is from the DTO — null if not provided
        Message message = Message.builder()
                .content(createMessageDTO.getContent())
                .channel(channel)
                .sender(sender)
                .relatedIssueKey(createMessageDTO.getRelatedIssueKey())
                .build();

        // 6. Add mentioned users if any
        if (createMessageDTO.getMentionedUserIds() != null
                && !createMessageDTO.getMentionedUserIds().isEmpty()) {

            Set<User> mentionedUsers = new HashSet<>(
                    userRepository.findAllById(createMessageDTO.getMentionedUserIds()));

            if (mentionedUsers.size() != createMessageDTO.getMentionedUserIds().size()) {
                throw new UserNotFoundException("One or more mentioned users not found");
            }

            for (User mentionedUser : mentionedUsers) {
                boolean isInWorkspace = workspaceMemberRepository
                        .findByWorkspaceIdAndUserIdAndRemovedAtIsNull(
                                channel.getWorkspace().getId(), mentionedUser.getId())
                        .isPresent();

                if (!isInWorkspace) {
                    throw new UserAccessDeniedException("Mentioned user is not a member of this workspace");
                }

                if (channel.getIsPrivate()) {
                    boolean isInChannel = channel.getMembers().stream()
                            .anyMatch(member -> member.getId().equals(mentionedUser.getId()));

                    if (!isInChannel) {
                        throw new UserAccessDeniedException("Mentioned user is not a member of this private channel");
                    }
                }
            }

            message.setMentions(mentionedUsers);
        }

        Message savedMessage = messageRepository.save(message);
        log.info("Message sent successfully with ID: {}", savedMessage.getId());

        MessageResponseDTO responseDTO = convertToResponseDTO(savedMessage);

        eventPublisher.publishEvent(new MessageChangedEvent(
                savedMessage.getId(), channel.getId(), MessageChangedEvent.Action.CREATE, savedMessage.getContent()));
        broadcastMessage(responseDTO);

        return responseDTO;
    }

    @Override
    @Transactional(readOnly = true)
    public MessageResponseDTO getMessageById(Long channelId, Long messageId, String userEmail) {
        log.info("Fetching message: {} for user: {}", messageId, userEmail);

        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new UserNotFoundException("User not found with email: " + userEmail));

        requireActiveUser(user);

        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFoundException("Message not found with ID: " + messageId));

        requireMessageChannel(message, channelId);
        requireChannelAccess(message.getChannel(), user);

        return convertToResponseDTO(message);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<MessageResponseDTO> getChannelMessages(Long channelId, String userEmail, Pageable pageable) {
        log.info("Fetching messages for channel: {} for user: {}", channelId, userEmail);

        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new UserNotFoundException("User not found with email: " + userEmail));

        requireActiveUser(user);

        Channel channel = channelRepository.findById(channelId)
                .orElseThrow(() -> new ChannelNotFoundException("Channel not found with ID: " + channelId));
        requireChannelAccess(channel, user);

        Page<Message> messages = messageRepository.findByChannelIdPaginated(channelId, pageable);
        return messages.map(this::convertToResponseDTO);
    }

    @Override
    public MessageResponseDTO editMessage(Long channelId, Long messageId, UpdateMessageDTO updateMessageDTO, String userEmail) {
        log.info("Editing message: {} by user: {}", messageId, userEmail);

        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new UserNotFoundException("User not found with email: " + userEmail));

        requireActiveUser(user);

        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFoundException("Message not found with ID: " + messageId));
        requireMessageChannel(message, channelId);
        requireChannelAccess(message.getChannel(), user);
        requireWorkspaceWritable(message.getChannel().getWorkspace());

        if (!message.getSender().getId().equals(user.getId())) {
            throw new UserAccessDeniedException("You can only edit your own messages");
        }

        if (updateMessageDTO.getMentionedUserIds() != null) {
            Set<User> mentionedMembers =
                    new HashSet<>(userRepository.findAllById(updateMessageDTO.getMentionedUserIds()));

            if (mentionedMembers.size() != updateMessageDTO.getMentionedUserIds().size()) {
                throw new UserNotFoundException("One or more mentioned users not found");
            }

            Workspace workspace = message.getChannel().getWorkspace();

            for (User member : mentionedMembers) {
                boolean isInMember = workspaceMemberRepository
                        .findByWorkspaceIdAndUserIdAndRemovedAtIsNull(workspace.getId(), member.getId())
                        .isPresent();

                if (!isInMember) {
                    throw new UserAccessDeniedException("Mentioned user is not part of workspace");
                }

                if (message.getChannel().getIsPrivate()) {
                    boolean isInChannel = message.getChannel().getMembers().stream()
                            .anyMatch(channelMember -> channelMember.getId().equals(member.getId()));

                    if (!isInChannel) {
                        throw new UserAccessDeniedException("Mentioned user is not part of private channel");
                    }
                }
            }

            message.setMentions(mentionedMembers);
        }

        boolean contentChanged = updateMessageDTO.getContent() != null
                && !updateMessageDTO.getContent().isEmpty()
                && !updateMessageDTO.getContent().equals(message.getContent());
        if (updateMessageDTO.getContent() != null && !updateMessageDTO.getContent().isEmpty()) {
            message.setContent(updateMessageDTO.getContent());
            message.setIsEdited(true);
        }

        Message updatedMessage = messageRepository.save(message);
        log.info("Message edited successfully with ID: {}", updatedMessage.getId());

        MessageResponseDTO responseDTO = convertToResponseDTO(updatedMessage);

        if (contentChanged) {
            eventPublisher.publishEvent(new MessageChangedEvent(
                    updatedMessage.getId(), updatedMessage.getChannel().getId(),
                    MessageChangedEvent.Action.UPDATE, updatedMessage.getContent()));
        }
        broadcastMessage(responseDTO);

        return responseDTO;
    }

    @Override
    public void deleteMessage(Long channelId, Long messageId, String userEmail) {
        log.info("Deleting message: {} by user: {}", messageId, userEmail);

        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new UserNotFoundException("User not found with email: " + userEmail));

        requireActiveUser(user);

        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFoundException("Message not found with ID: " + messageId));
        requireMessageChannel(message, channelId);
        requireChannelAccess(message.getChannel(), user);
        requireWorkspaceWritable(message.getChannel().getWorkspace());

        if (!message.getSender().getId().equals(user.getId())) {
            throw new UserAccessDeniedException("You can only delete your own messages");
        }

        Long messageChannelId = message.getChannel().getId();
        eventPublisher.publishEvent(new MessageChangedEvent(
                message.getId(), messageChannelId, MessageChangedEvent.Action.DELETE, null));
        messageRepository.delete(message);
        log.info("Message deleted successfully with ID: {}", messageId);

        broadcastMessageDeleted(messageChannelId, messageId);
    }

    @Override
    public MessageResponseDTO importSlackMessage(Long channelId, String content, String integrationUserEmail) {
        User integrationUser = userRepository.findByEmail(integrationUserEmail)
                .orElseThrow(() -> new UserNotFoundException("Slack integration user is not configured"));
        requireActiveUser(integrationUser);

        Channel channel = channelRepository.findById(channelId)
                .orElseThrow(() -> new ChannelNotFoundException("Channel not found with ID: " + channelId));
        requireChannelAccess(channel, integrationUser);
        requireWorkspaceWritable(channel.getWorkspace());

        Message message = Message.builder()
                .content(content)
                .channel(channel)
                .sender(integrationUser)
                .build();
        Message savedMessage = messageRepository.save(message);
        MessageResponseDTO responseDTO = convertToResponseDTO(savedMessage);
        broadcastMessage(responseDTO);
        return responseDTO;
    }

    @Override
    @Transactional(noRollbackFor = MessageNotFoundException.class)
    public MessageResponseDTO updateSlackMessage(
            Long channelId, Long messageId, String content, String integrationUserEmail) {
        User integrationUser = userRepository.findByEmail(integrationUserEmail)
                .orElseThrow(() -> new UserNotFoundException("Slack integration user is not configured"));
        requireActiveUser(integrationUser);

        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFoundException("Message not found with ID: " + messageId));
        requireMessageChannel(message, channelId);
        requireChannelAccess(message.getChannel(), integrationUser);
        requireWorkspaceWritable(message.getChannel().getWorkspace());

        message.setContent(content);
        message.setIsEdited(true);
        Message savedMessage = messageRepository.save(message);
        MessageResponseDTO responseDTO = convertToResponseDTO(savedMessage);
        broadcastMessage(responseDTO);
        return responseDTO;
    }

    @Override
    @Transactional(noRollbackFor = MessageNotFoundException.class)
    public void deleteSlackMessage(Long channelId, Long messageId, String integrationUserEmail) {
        User integrationUser = userRepository.findByEmail(integrationUserEmail)
                .orElseThrow(() -> new UserNotFoundException("Slack integration user is not configured"));
        requireActiveUser(integrationUser);

        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFoundException("Message not found with ID: " + messageId));
        requireMessageChannel(message, channelId);
        requireChannelAccess(message.getChannel(), integrationUser);
        requireWorkspaceWritable(message.getChannel().getWorkspace());

        messageRepository.delete(message);
        broadcastMessageDeleted(channelId, messageId);
    }

    private void broadcastMessageDeleted(Long channelId, Long messageId) {
        try {
            String payload = objectMapper.writeValueAsString(java.util.Map.of(
                    "event", "MESSAGE_DELETED",
                    "channelId", channelId,
                    "messageId", messageId));
            messagingTemplate.convertAndSend(messageTopic(channelId), payload);
        } catch (Exception e) {
            log.error("Failed to broadcast websocket message", e);
        }
    }

    @Override
    public MessageResponseDTO addReaction(Long channelId, Long messageId, String emoji, String userEmail) {
        log.info("Adding reaction: {} to message: {} by user: {}", emoji, messageId, userEmail);

        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new UserNotFoundException("User not found with email: " + userEmail));

        requireActiveUser(user);

        Message message = messageRepository.findByIdForUpdate(messageId)
                .orElseThrow(() -> new MessageNotFoundException("Message not found with ID: " + messageId));
        requireMessageChannel(message, channelId);
        requireChannelAccess(message.getChannel(), user);
        requireWorkspaceWritable(message.getChannel().getWorkspace());

        if (messageReactionRepository.findByMessageIdAndUserIdAndEmoji(messageId, user.getId(), emoji).isEmpty()) {
            MessageReaction reaction = MessageReaction.builder()
                    .message(message)
                    .user(user)
                    .emoji(emoji)
                    .build();
            messageReactionRepository.save(reaction);
            message.getReactions().merge(emoji, 1, Integer::sum);
        }

        Message updatedMessage = messageRepository.save(message);
        log.info("Reaction added successfully to message: {}", messageId);

        MessageResponseDTO responseDTO = convertToResponseDTO(updatedMessage);
        broadcastMessage(responseDTO);
        return responseDTO;
    }

    @Override
    public MessageResponseDTO removeReaction(Long channelId, Long messageId, String emoji, String userEmail) {
        log.info("Removing reaction: {} from message: {} by user: {}", emoji, messageId, userEmail);

        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new UserNotFoundException("User not found with email: " + userEmail));

        requireActiveUser(user);

        Message message = messageRepository.findByIdForUpdate(messageId)
                .orElseThrow(() -> new MessageNotFoundException("Message not found with ID: " + messageId));
        requireMessageChannel(message, channelId);
        requireChannelAccess(message.getChannel(), user);
        requireWorkspaceWritable(message.getChannel().getWorkspace());

        messageReactionRepository.findByMessageIdAndUserIdAndEmoji(messageId, user.getId(), emoji)
                .ifPresent(reaction -> {
                    messageReactionRepository.delete(reaction);
                    if (message.getReactions().containsKey(emoji)) {
                        int count = message.getReactions().get(emoji);
                        if (count > 1) {
                            message.getReactions().put(emoji, count - 1);
                        } else {
                            message.getReactions().remove(emoji);
                        }
                    }
                });

        Message updatedMessage = messageRepository.save(message);
        log.info("Reaction removed successfully from message: {}", messageId);

        MessageResponseDTO responseDTO = convertToResponseDTO(updatedMessage);
        broadcastMessage(responseDTO);
        return responseDTO;
    }

    private MessageResponseDTO convertToResponseDTO(Message message) {
        return MessageResponseDTO.builder()
                .id(message.getId())
                .content(message.getContent())
                .channelId(message.getChannel().getId())
                .channelName(message.getChannel().getName())
                .senderId(message.getSender().getId())
                .senderName(message.getSender().getName())
                .senderEmail(message.getSender().getEmail())
                .createdAt(message.getCreatedAt())
                .updatedAt(message.getUpdatedAt())
                .isEdited(message.getIsEdited())
                .reactions(message.getReactions())
                .relatedIssueKey(message.getRelatedIssueKey())   // new field — null if not linked
                .mentions(message.getMentions().stream()
                        .map(user -> MessageResponseDTO.UserMinimalDTO.builder()
                                .id(user.getId())
                                .name(user.getName())
                                .email(user.getEmail())
                                .build())
                        .collect(Collectors.toSet()))
                .build();
    }

    private void requireActiveUser(User user) {
        if (UserStatus.BANNED.equals(user.getStatus())) {
            throw new UserBannedException("Your account has been banned. You cannot perform this action.");
        }
        if (user.getDeletedAt() != null || !UserStatus.ACTIVE.equals(user.getStatus())) {
            throw new UserNotFoundException("User account is inactive");
        }
    }

    private void requireChannelAccess(Channel channel, User user) {
        boolean isWorkspaceMember = workspaceMemberRepository
                .findByWorkspaceIdAndUserIdAndRemovedAtIsNull(channel.getWorkspace().getId(), user.getId())
                .isPresent();
        if (!isWorkspaceMember) {
            throw new UserAccessDeniedException("You are not a member of this workspace");
        }
        if (channel.getIsPrivate() && !channel.getMembers().contains(user)) {
            throw new UserAccessDeniedException("You are not a member of this private channel");
        }
    }

    private void requireMessageChannel(Message message, Long channelId) {
        if (!message.getChannel().getId().equals(channelId)) {
            throw new MessageNotFoundException("Message not found in channel: " + channelId);
        }
    }

    private void requireWorkspaceWritable(Workspace workspace) {
        if (workspace.getSuspended()) {
            throw new WorkspaceSuspendedException("Cannot modify messages in a suspended workspace");
        }
    }

    private void broadcastMessage(MessageResponseDTO responseDTO) {
        try {
            String payload = objectMapper.writeValueAsString(responseDTO);
            messagingTemplate.convertAndSend(messageTopic(responseDTO.getChannelId()), payload);
        } catch (Exception exception) {
            log.error("Failed to broadcast message update for channel {}", responseDTO.getChannelId(), exception);
        }
    }

    private String messageTopic(Long channelId) {
        return "/topic/channels/" + channelId + "/messages";
    }
}
