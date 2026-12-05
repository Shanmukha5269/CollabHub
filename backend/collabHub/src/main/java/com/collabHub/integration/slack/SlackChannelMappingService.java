package com.collabHub.integration.slack;

import com.collabHub.channel.entity.Channel;
import com.collabHub.channel.repository.ChannelRepository;
import com.collabHub.common.exception.ChannelNotFoundException;
import com.collabHub.common.exception.UserAccessDeniedException;
import com.collabHub.common.exception.UserNotFoundException;
import com.collabHub.integration.slack.dto.SlackChannelMappingResponse;
import com.collabHub.integration.slack.entity.SlackChannelMapping;
import com.collabHub.integration.slack.repository.SlackChannelMappingRepository;
import com.collabHub.integration.slack.repository.SlackMessageMappingRepository;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SlackChannelMappingService {

    private final ChannelRepository channelRepository;
    private final SlackChannelMappingRepository mappingRepository;
    private final SlackMessageMappingRepository messageMappingRepository;
    private final UserRepository userRepository;

    @Transactional
    public SlackChannelMappingResponse setMapping(Long channelId, String slackChannelId, String userEmail) {
        Channel channel = channelRepository.findById(channelId)
                .orElseThrow(() -> new ChannelNotFoundException("Channel not found with ID: " + channelId));
        requireWorkspaceOwner(channel, userEmail);

        mappingRepository.findBySlackChannelId(slackChannelId)
                .filter(existing -> !existing.getChannel().getId().equals(channelId))
                .ifPresent(existing -> {
                    throw new IllegalArgumentException("Slack channel is already mapped");
                });

        SlackChannelMapping mapping = mappingRepository.findByChannelId(channelId)
                .orElseGet(() -> SlackChannelMapping.builder().channel(channel).build());
        if (mapping.getSlackChannelId() != null && !mapping.getSlackChannelId().equals(slackChannelId)) {
            messageMappingRepository.deleteByInternalChannelId(channelId);
        }
        mapping.setSlackChannelId(slackChannelId);
        return toResponse(mappingRepository.save(mapping));
    }

    @Transactional(readOnly = true)
    public SlackChannelMappingResponse getMapping(Long channelId, String userEmail) {
        Channel channel = channelRepository.findById(channelId)
                .orElseThrow(() -> new ChannelNotFoundException("Channel not found with ID: " + channelId));
        requireWorkspaceOwner(channel, userEmail);

        SlackChannelMapping mapping = mappingRepository.findByChannelId(channelId)
                .orElseThrow(() -> new IllegalArgumentException("Channel does not have a Slack mapping"));
        return toResponse(mapping);
    }

    @Transactional
    public void deleteMapping(Long channelId, String userEmail) {
        Channel channel = channelRepository.findById(channelId)
                .orElseThrow(() -> new ChannelNotFoundException("Channel not found with ID: " + channelId));
        requireWorkspaceOwner(channel, userEmail);
        mappingRepository.findByChannelId(channelId).ifPresent(mapping -> {
            messageMappingRepository.deleteByInternalChannelId(channelId);
            mappingRepository.delete(mapping);
        });
    }

    private void requireWorkspaceOwner(Channel channel, String userEmail) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new UserNotFoundException("User not found with email: " + userEmail));
        if (user.getDeletedAt() != null || !UserStatus.ACTIVE.equals(user.getStatus())) {
            throw new UserAccessDeniedException("Only an active workspace owner can manage Slack mappings");
        }
        if (!channel.getWorkspace().getOwner().getId().equals(user.getId())) {
            throw new UserAccessDeniedException("Only the workspace owner can manage Slack mappings");
        }
        if (channel.getWorkspace().getSuspended()) {
            throw new UserAccessDeniedException("Cannot manage integrations for a suspended workspace");
        }
    }

    private SlackChannelMappingResponse toResponse(SlackChannelMapping mapping) {
        return SlackChannelMappingResponse.builder()
                .channelId(mapping.getChannel().getId())
                .channelName(mapping.getChannel().getName())
                .slackChannelId(mapping.getSlackChannelId())
                .build();
    }
}
