package com.collabHub.integration.slack.entity;

import com.collabHub.channel.entity.Channel;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "slack_channel_mappings", uniqueConstraints = {
        @UniqueConstraint(name = "uk_slack_mapping_channel", columnNames = "channel_id"),
        @UniqueConstraint(name = "uk_slack_mapping_external_channel", columnNames = "slack_channel_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SlackChannelMapping {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "channel_id", nullable = false)
    private Channel channel;

    @Column(name = "slack_channel_id", nullable = false, length = 80)
    private String slackChannelId;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
