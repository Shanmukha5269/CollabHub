package com.collabHub.integration.jira.entity;

import com.collabHub.issue.entity.IssueStatus;
import com.collabHub.project.entity.Project;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.MapKeyEnumerated;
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
import java.util.EnumMap;
import java.util.Map;

@Entity
@Table(name = "jira_project_mappings", uniqueConstraints = {
        @UniqueConstraint(name = "uk_jira_mapping_project", columnNames = "project_id"),
        @UniqueConstraint(name = "uk_jira_mapping_external_project", columnNames = "jira_project_key")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JiraProjectMapping {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(name = "jira_project_key", nullable = false, length = 10)
    private String jiraProjectKey;

    @ElementCollection
    @CollectionTable(name = "jira_project_status_mappings",
            joinColumns = @JoinColumn(name = "mapping_id"))
    @MapKeyEnumerated(EnumType.STRING)
    @MapKeyColumn(name = "internal_status", nullable = false, length = 20)
    @Column(name = "jira_status_name", nullable = false, length = 100)
    @Builder.Default
    private Map<IssueStatus, String> statusMappings = new EnumMap<>(IssueStatus.class);

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
