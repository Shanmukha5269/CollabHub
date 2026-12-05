package com.collabHub.message.service;

import com.collabHub.message.dto.CreateMessageDTO;
import com.collabHub.message.dto.MessageResponseDTO;
import com.collabHub.message.dto.UpdateMessageDTO;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;


public interface MessageService {

    /**
     * Send a message to a channel
     */
    MessageResponseDTO sendMessage(Long channelId, CreateMessageDTO createMessageDTO, String senderEmail);

    /**
     * Get a message by ID
     */
    MessageResponseDTO getMessageById(Long channelId, Long messageId, String userEmail);

    /**
     * Get all messages in a channel (paginated)
     */
    Page<MessageResponseDTO> getChannelMessages(Long channelId, String userEmail, Pageable pageable);

    /**
     * Edit a message (only sender can edit)
     */
    MessageResponseDTO editMessage(Long channelId, Long messageId, UpdateMessageDTO updateMessageDTO, String userEmail);

    /**
     * Delete a message
     */
    void deleteMessage(Long channelId, Long messageId, String userEmail);

    /**
     * Add a reaction to a message
     */
    MessageResponseDTO addReaction(Long channelId, Long messageId, String emoji, String userEmail);

    /**
     * Remove a reaction from a message
     */
    MessageResponseDTO removeReaction(Long channelId, Long messageId, String emoji, String userEmail);

    /**
     * Imports a Slack message under the configured integration account without
     * enqueueing another Slack synchronization event.
     */
    MessageResponseDTO importSlackMessage(Long channelId, String content, String integrationUserEmail);

    /**
     * Applies a Slack message edit to its linked CollabHub message.
     */
    MessageResponseDTO updateSlackMessage(Long channelId, Long messageId, String content, String integrationUserEmail);

    /**
     * Applies a Slack message deletion to its linked CollabHub message.
     */
    void deleteSlackMessage(Long channelId, Long messageId, String integrationUserEmail);
}
