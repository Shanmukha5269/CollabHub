package com.collabHub.integration.jira;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JiraSignatureVerifierTest {

    private static final String SECRET = "jira-webhook-test-secret";

    @Test
    void acceptsValidSignatureAndRejectsTamperedPayload() throws Exception {
        JiraSignatureVerifier verifier = new JiraSignatureVerifier(properties());
        String body = "{\"webhookEvent\":\"jira:issue_created\"}";
        String signature = signature(body);

        assertTrue(verifier.isValid(body, signature));
        assertFalse(verifier.isValid(body + " ", signature));
    }

    @Test
    void rejectsUnsupportedSignatureMethodAndMissingSecret() throws Exception {
        JiraSignatureVerifier verifier = new JiraSignatureVerifier(properties());
        String signature = signature("{}");

        assertFalse(verifier.isValid("{}", "sha1=" + signature.substring("sha256=".length())));
        assertFalse(new JiraSignatureVerifier(new JiraProperties()).isValid("{}", signature));
    }

    private JiraProperties properties() {
        JiraProperties properties = new JiraProperties();
        properties.setWebhookSecret(SECRET);
        return properties;
    }

    private String signature(String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return "sha256=" + HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }
}
