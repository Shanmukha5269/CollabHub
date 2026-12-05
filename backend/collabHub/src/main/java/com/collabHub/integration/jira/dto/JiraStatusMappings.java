package com.collabHub.integration.jira.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class JiraStatusMappings {

    @NotBlank
    @Size(max = 100)
    private String todo;

    @NotBlank
    @Size(max = 100)
    private String inProgress;

    @NotBlank
    @Size(max = 100)
    private String inReview;

    @NotBlank
    @Size(max = 100)
    private String done;
}
