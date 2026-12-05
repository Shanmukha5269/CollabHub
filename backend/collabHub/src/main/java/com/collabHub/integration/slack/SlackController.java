package com.collabHub.integration.slack;

import com.collabHub.common.util.SecurityUtil;
import com.collabHub.integration.slack.dto.SlackChannelMappingRequest;
import com.collabHub.integration.slack.dto.SlackChannelMappingResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/integrations/slack")
@RequiredArgsConstructor
public class SlackController {

    private final SlackChannelMappingService mappingService;

    @PutMapping("/channels/{channelId}")
    public ResponseEntity<SlackChannelMappingResponse> setChannelMapping(
            @PathVariable Long channelId,
            @Valid @RequestBody SlackChannelMappingRequest request) {
        return ResponseEntity.ok(mappingService.setMapping(
                channelId, request.getSlackChannelId().trim(), SecurityUtil.getCurrentUserEmail()));
    }

    @GetMapping("/channels/{channelId}")
    public ResponseEntity<SlackChannelMappingResponse> getChannelMapping(@PathVariable Long channelId) {
        return ResponseEntity.ok(mappingService.getMapping(channelId, SecurityUtil.getCurrentUserEmail()));
    }

    @DeleteMapping("/channels/{channelId}")
    public ResponseEntity<Void> deleteChannelMapping(@PathVariable Long channelId) {
        mappingService.deleteMapping(channelId, SecurityUtil.getCurrentUserEmail());
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}
