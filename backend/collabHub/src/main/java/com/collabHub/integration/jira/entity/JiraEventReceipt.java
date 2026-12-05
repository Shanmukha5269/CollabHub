package com.collabHub.integration.jira.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "jira_event_receipts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JiraEventReceipt {

    @Id
    @Column(name = "event_id", length = 100)
    private String eventId;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime receivedAt;
}
