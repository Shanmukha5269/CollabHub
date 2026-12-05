package com.collabHub.integration.jira;

import com.collabHub.common.exception.UserAccessDeniedException;
import com.collabHub.common.exception.UserBannedException;
import com.collabHub.common.exception.UserNotFoundException;
import com.collabHub.common.exception.WorkspaceSuspendedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/integrations/jira")
@RequiredArgsConstructor
@Slf4j
public class JiraWebhookController {

    private final JiraProperties properties;
    private final JiraSignatureVerifier signatureVerifier;
    private final JiraWebhookService webhookService;

    @PostMapping("/webhook")
    public ResponseEntity<?> receiveEvent(
            @RequestHeader("X-Atlassian-Webhook-Identifier") String eventId,
            @RequestHeader("X-Hub-Signature") String signature,
            @RequestBody String rawBody) {
        if (properties.getWebhookSecret() == null || properties.getWebhookSecret().isBlank()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
        if (!signatureVerifier.isValid(rawBody, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            webhookService.processVerifiedRequest(eventId, rawBody);
            return ResponseEntity.ok(Map.of("ok", true));
        } catch (ResponseStatusException exception) {
            return ResponseEntity.status(exception.getStatusCode()).build();
        } catch (UserNotFoundException | UserBannedException | UserAccessDeniedException
                 | WorkspaceSuspendedException exception) {
            log.error("Jira event cannot be applied with the configured integration account", exception);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
    }
}
