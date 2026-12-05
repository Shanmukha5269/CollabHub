package com.collabHub.integration.slack.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "slack_message_mappings", uniqueConstraints = {
        @UniqueConstraint(name = "uk_slack_message_mapping_internal", columnNames = "internal_message_id"),
        @UniqueConstraint(name = "uk_slack_message_mapping_external",
                columnNames = {"slack_channel_id", "slack_timestamp"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SlackMessageMapping {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "internal_message_id", nullable = false)
    private Long internalMessageId;

    @Column(name = "internal_channel_id", nullable = false)
    private Long internalChannelId;

    @Column(name = "slack_channel_id", nullable = false, length = 80)
    private String slackChannelId;

    @Column(name = "slack_timestamp", nullable = false, length = 40)
    private String slackTimestamp;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private Origin origin = Origin.COLLABHUB;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    public enum Origin {
        COLLABHUB,
        SLACK
    }
}
