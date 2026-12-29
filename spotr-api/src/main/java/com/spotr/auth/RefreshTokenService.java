package com.spotr.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.spotr.common.ApiException;

/**
 * Long-lived "stay signed in" tokens, one per device.
 * The raw token goes to the browser in a cookie; the database only ever sees its SHA-256 hash.
 */
@Service
public class RefreshTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshTokenRepository tokens;
    private final Duration refreshTtl;

    public RefreshTokenService(RefreshTokenRepository tokens, @Value("${spotr.auth.refresh-ttl}") Duration refreshTtl) {
        this.tokens = tokens;
        this.refreshTtl = refreshTtl;
    }

    public Duration ttl() {
        return refreshTtl;
    }

    /** Creates a new token for a device and returns the raw value (only time it exists outside the browser). */
    @Transactional
    public String issue(UUID staffId) {
        String raw = newRawToken();
        tokens.save(new RefreshToken(staffId, hash(raw), Instant.now().plus(refreshTtl)));
        return raw;
    }

    /** Uses up a token and returns whose it was. Unknown, expired, revoked or already-used → 401. */
    @Transactional
    public UUID consume(String raw) {
        if (raw == null || raw.isBlank()) {
            throw ApiException.unauthorized("please sign in again");
        }
        String hash = hash(raw);
        if (tokens.revokeIfActive(hash, Instant.now()) != 1) {
            throw ApiException.unauthorized("please sign in again");
        }
        return tokens.findByTokenHash(hash).orElseThrow().getStaffId();
    }

    /** Sign out this device. Quietly does nothing for an unknown or already-revoked token. */
    @Transactional
    public void revoke(String raw) {
        if (raw != null && !raw.isBlank()) {
            tokens.revokeIfActive(hash(raw), Instant.now());
        }
    }

    /** 32 random bytes as URL-safe text: the value that goes in the cookie. Shared with member tokens (PRD-004 Q7). */
    public static String newRawToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** SHA-256 of a raw token as 64 hex characters: the only form stored in the database. */
    public static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every JVM ships SHA-256
        }
    }
}
