package com.example.jira.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class JwtUtil {

    // Token is valid for 24 hours
    private static final long EXPIRY_MILLIS = 24L * 60 * 60 * 1000;

    private final byte[] secret;

    public JwtUtil(@Value("${JWT_SECRET}") String secret) {
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException("JWT_SECRET must be at least 32 characters long");
        }
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    // Create a signed token for a user
    public String generateToken(String userId, String email, String role) {
        String safeRole = (role == null || role.isBlank()) ? "USER" : role;
        long expiresAtSeconds = (System.currentTimeMillis() + EXPIRY_MILLIS) / 1000;

        String header = encode("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
        String payload = encode(
                "{\"sub\":\"" + escape(userId) + "\","
                        + "\"email\":\"" + escape(email) + "\","
                        + "\"role\":\"" + escape(safeRole) + "\","
                        + "\"exp\":" + expiresAtSeconds + "}");

        String data = header + "." + payload;
        return data + "." + sign(data);
    }

    // Returns the claims (id, email, role) if the token is valid, otherwise null
    public Map<String, String> validate(String token) {
        if (token == null) {
            return null;
        }

        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            return null;
        }

        // 1) The signature must match
        String data = parts[0] + "." + parts[1];
        byte[] expected = sign(data).getBytes(StandardCharsets.UTF_8);
        byte[] actual = parts[2].getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, actual)) {
            return null;
        }

        // 2) Read the payload
        String json;
        try {
            json = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return null;
        }

        // 3) The token must not be expired
        String exp = readNumber(json, "exp");
        if (exp == null || Long.parseLong(exp) < System.currentTimeMillis() / 1000) {
            return null;
        }

        String id = readText(json, "sub");
        if (id == null) {
            return null;
        }

        Map<String, String> claims = new HashMap<>();
        claims.put("id", id);
        claims.put("email", readText(json, "email"));
        claims.put("role", readText(json, "role"));
        return claims;
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            byte[] signature = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(signature);
        } catch (Exception e) {
            throw new IllegalStateException("Could not sign token", e);
        }
    }

    private String encode(String text) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    private String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private String readText(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\":\"([^\"]*)\"").matcher(json);
        return m.find() ? m.group(1) : null;
    }

    private String readNumber(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\":(\\d+)").matcher(json);
        return m.find() ? m.group(1) : null;
    }
}