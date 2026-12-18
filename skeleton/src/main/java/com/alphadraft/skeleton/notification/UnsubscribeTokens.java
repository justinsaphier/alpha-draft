package com.alphadraft.skeleton.notification;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// The token in an email's unsubscribe link: "<user id>.<kind>.<signature>". It can only turn that one
// kind of email on or off for that one player, so it needs no sign-in and never runs out. It is signed
// with the app's secret, so nobody can make one for someone else.
@Component
public class UnsubscribeTokens {

    public record Claim(long userId, NotificationType type) {
    }

    // Keeps these signatures apart from sign-in tokens, which use the same secret.
    private static final String PURPOSE = "alpha-draft:unsubscribe:";
    private static final int SIGNATURE_BYTES = 18;

    private final SecretKeySpec key;

    public UnsubscribeTokens(@Value("${app.jwt.secret}") String secret) {
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    public String issue(long userId, NotificationType type) {
        String claim = userId + "." + type.name();
        return claim + "." + sign(claim);
    }

    public Optional<Claim> read(String token) {
        String[] parts = token == null ? new String[0] : token.trim().split("\\.");
        if (parts.length != 3 || !parts[0].matches("\\d{1,18}")) {
            return Optional.empty();
        }
        byte[] expected = sign(parts[0] + "." + parts[1]).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, parts[2].getBytes(StandardCharsets.UTF_8))) {
            return Optional.empty();
        }
        return NotificationType.of(parts[1]).map(type -> new Claim(Long.parseLong(parts[0]), type));
    }

    private String sign(String claim) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            byte[] signature = mac.doFinal((PURPOSE + claim).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOf(signature, SIGNATURE_BYTES));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
