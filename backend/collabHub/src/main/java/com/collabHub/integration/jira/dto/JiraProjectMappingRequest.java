package com.collabHub.integration.jira.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class JiraProjectMappingRequest {

    @NotBlank
    @Pattern(regexp = "[A-Za-z][A-Za-z0-9]{0,9}", message = "Jira project key must be 1-10 letters or digits")
    private String jiraProjectKey;

    @NotNull
    @Valid
    private JiraStatusMappings statuses;
}
