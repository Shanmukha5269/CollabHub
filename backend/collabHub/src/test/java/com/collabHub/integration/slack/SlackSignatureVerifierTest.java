package com.collabHub.integration.slack;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SlackSignatureVerifierTest {

    private static final String SECRET = "test-signing-secret";

    @Test
    void acceptsValidSignatureForRecentRequest() throws Exception {
        SlackSignatureVerifier verifier = new SlackSignatureVerifier(properties());
        String timestamp = Long.toString(Instant.now().getEpochSecond());
        String body = "{\"type\":\"url_verification\",\"challenge\":\"challenge\"}";

        assertTrue(verifier.isValid(body, timestamp, signature(body, timestamp)));
    }

    @Test
    void rejectsTamperedBodyAndStaleRequest() throws Exception {
        SlackSignatureVerifier verifier = new SlackSignatureVerifier(properties());
        String timestamp = Long.toString(Instant.now().getEpochSecond());
        String body = "{\"type\":\"event_callback\"}";

        assertFalse(verifier.isValid(body + " ", timestamp, signature(body, timestamp)));

        String staleTimestamp = Long.toString(Instant.now().minusSeconds(301).getEpochSecond());
        assertFalse(verifier.isValid(body, staleTimestamp, signature(body, staleTimestamp)));
    }

    @Test
    void rejectsRequestsWhenSigningSecretIsNotConfigured() {
        assertFalse(new SlackSignatureVerifier(new SlackProperties())
                .isValid("{}", Long.toString(Instant.now().getEpochSecond()), "v0=invalid"));
    }

    private SlackProperties properties() {
        SlackProperties properties = new SlackProperties();
        properties.setSigningSecret(SECRET);
        return properties;
    }

    private String signature(String body, String timestamp) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal(("v0:" + timestamp + ":" + body).getBytes(StandardCharsets.UTF_8));
        return "v0=" + HexFormat.of().formatHex(digest);
    }
}
