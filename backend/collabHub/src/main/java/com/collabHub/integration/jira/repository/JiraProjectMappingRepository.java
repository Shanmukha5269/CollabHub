package com.collabHub.integration.jira.repository;

import com.collabHub.integration.jira.entity.JiraProjectMapping;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface JiraProjectMappingRepository extends JpaRepository<JiraProjectMapping, Long> {

    Optional<JiraProjectMapping> findByProjectId(Long projectId);

    Optional<JiraProjectMapping> findByJiraProjectKey(String jiraProjectKey);
}
