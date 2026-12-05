package com.collabHub.integration.jira.repository;

import com.collabHub.integration.jira.entity.JiraIssueMapping;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface JiraIssueMappingRepository extends JpaRepository<JiraIssueMapping, Long> {

    Optional<JiraIssueMapping> findByIssueId(Long issueId);

    Optional<JiraIssueMapping> findByJiraIssueId(String jiraIssueId);

    Optional<JiraIssueMapping> findByJiraIssueKey(String jiraIssueKey);

    void deleteByIssueId(Long issueId);

    @Modifying
    @Query("DELETE FROM JiraIssueMapping mapping WHERE mapping.issue.project.id = :projectId")
    void deleteByInternalProjectId(@Param("projectId") Long projectId);
}
