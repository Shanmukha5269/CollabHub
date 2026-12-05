package com.collabHub.integration.slack.repository;

import com.collabHub.integration.slack.entity.SlackMessageMapping;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SlackMessageMappingRepository extends JpaRepository<SlackMessageMapping, Long> {

    Optional<SlackMessageMapping> findByInternalMessageId(Long internalMessageId);

    void deleteByInternalChannelId(Long internalChannelId);

    Optional<SlackMessageMapping> findBySlackChannelIdAndSlackTimestamp(
            String slackChannelId,
            String slackTimestamp);
}
