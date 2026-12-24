package com.spotr.auth;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One signed-in device. Only the SHA-256 hash of the token is stored. */
@Entity
@Table(name = "staff_refresh_tokens")
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "staff_id")
    private UUID staffId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "token_hash", length = 64)
    private String tokenHash;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    protected RefreshToken() {
        // for JPA
    }

    RefreshToken(UUID staffId, String tokenHash, Instant expiresAt) {
        this.staffId = staffId;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }

    UUID getStaffId() { return staffId; }
}
