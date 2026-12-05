package com.collabHub.integration.slack;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;

@Component
public class SlackSignatureVerifier {

    private static final Duration MAX_REQUEST_AGE = Duration.ofMinutes(5);
    private final SlackProperties properties;

    public SlackSignatureVerifier(SlackProperties properties) {
        this.properties = properties;
    }

    public boolean isValid(String requestBody, String timestamp, String signature) {
        if (properties.getSigningSecret() == null || properties.getSigningSecret().isBlank()
                || requestBody == null || timestamp == null || signature == null) {
            return false;
        }

        final long requestEpochSeconds;
        try {
            requestEpochSeconds = Long.parseLong(timestamp);
        } catch (NumberFormatException exception) {
            return false;
        }

        long currentEpochSeconds = Instant.now().getEpochSecond();
        if (requestEpochSeconds < currentEpochSeconds - MAX_REQUEST_AGE.getSeconds()
                || requestEpochSeconds > currentEpochSeconds + MAX_REQUEST_AGE.getSeconds()) {
            return false;
        }

        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(
                    properties.getSigningSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(("v0:" + timestamp + ":" + requestBody).getBytes(StandardCharsets.UTF_8));
            String expected = "v0=" + HexFormat.of().formatHex(digest);
            return MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.US_ASCII),
                    signature.getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to verify Slack request signature", exception);
        }
    }
}
