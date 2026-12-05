package com.collabHub.integration.jira.dto;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class JiraProjectMappingResponse {

    Long projectId;
    String projectName;
    String jiraProjectKey;
    JiraStatusMappings statuses;
}
