package com.collabHub.integration.slack.repository;

import com.collabHub.integration.slack.entity.SlackChannelMapping;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SlackChannelMappingRepository extends JpaRepository<SlackChannelMapping, Long> {

    Optional<SlackChannelMapping> findByChannelId(Long channelId);

    Optional<SlackChannelMapping> findBySlackChannelId(String slackChannelId);
}
