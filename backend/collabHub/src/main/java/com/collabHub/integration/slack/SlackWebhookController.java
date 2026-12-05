package com.collabHub.integration.slack;

import com.collabHub.common.exception.UserAccessDeniedException;
import com.collabHub.common.exception.UserBannedException;
import com.collabHub.common.exception.UserNotFoundException;
import com.collabHub.common.exception.WorkspaceSuspendedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/integrations/slack")
@RequiredArgsConstructor
@Slf4j
public class SlackWebhookController {

    private final SlackProperties properties;
    private final SlackSignatureVerifier signatureVerifier;
    private final SlackWebhookService webhookService;

    @PostMapping("/events")
    public ResponseEntity<?> receiveEvent(
            @RequestHeader("X-Slack-Request-Timestamp") String timestamp,
            @RequestHeader("X-Slack-Signature") String signature,
            @RequestBody String rawBody) {
        if (properties.getSigningSecret() == null || properties.getSigningSecret().isBlank()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
        if (!signatureVerifier.isValid(rawBody, timestamp, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        try {
            String challenge = webhookService.processVerifiedRequest(rawBody);
            if (challenge != null) {
                return ResponseEntity.ok(Map.of("challenge", challenge));
            }
            return ResponseEntity.ok(Map.of("ok", true));
        } catch (ResponseStatusException exception) {
            return ResponseEntity.status(exception.getStatusCode()).build();
        } catch (UserNotFoundException | UserBannedException | UserAccessDeniedException
                 | WorkspaceSuspendedException exception) {
            log.error("Slack event cannot be applied with the configured integration account", exception);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
    }
}
