package com.collabHub.integration.jira;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

@Component
public class JiraSignatureVerifier {

    private final JiraProperties properties;

    public JiraSignatureVerifier(JiraProperties properties) {
        this.properties = properties;
    }

    public boolean isValid(String requestBody, String signature) {
        if (properties.getWebhookSecret() == null || properties.getWebhookSecret().isBlank()
                || requestBody == null || signature == null) {
            return false;
        }
        int separator = signature.indexOf('=');
        if (separator <= 0 || !"sha256".equalsIgnoreCase(signature.substring(0, separator))) {
            return false;
        }

        final byte[] provided;
        try {
            provided = HexFormat.of().parseHex(signature.substring(separator + 1));
        } catch (IllegalArgumentException exception) {
            return false;
        }

        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(
                    properties.getWebhookSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = mac.doFinal(requestBody.getBytes(StandardCharsets.UTF_8));
            return MessageDigest.isEqual(expected, provided);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to verify Jira request signature", exception);
        }
    }
}
