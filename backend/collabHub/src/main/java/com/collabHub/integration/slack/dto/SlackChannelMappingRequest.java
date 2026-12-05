package com.collabHub.integration.slack.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SlackChannelMappingRequest {

    @NotBlank
    @Size(max = 80)
    @Pattern(regexp = "^[CGD][A-Z0-9]{2,79}$")
    private String slackChannelId;
}
