package com.collabHub.integration.jira.entity;

import com.collabHub.issue.entity.Issue;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "jira_issue_mappings", uniqueConstraints = {
        @UniqueConstraint(name = "uk_jira_mapping_internal_issue", columnNames = "issue_id"),
        @UniqueConstraint(name = "uk_jira_mapping_external_id", columnNames = "jira_issue_id"),
        @UniqueConstraint(name = "uk_jira_mapping_external_key", columnNames = "jira_issue_key")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JiraIssueMapping {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "issue_id", nullable = false)
    private Issue issue;

    @Column(name = "jira_issue_id", nullable = false, length = 40)
    private String jiraIssueId;

    @Column(name = "jira_issue_key", nullable = false, length = 40)
    private String jiraIssueKey;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
