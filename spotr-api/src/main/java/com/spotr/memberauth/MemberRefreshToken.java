package com.spotr.memberauth;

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

/** One member device that stays signed in (table `member_refresh_tokens`). Same idea as the staff RefreshToken. */
@Entity
@Table(name = "member_refresh_tokens")
public class MemberRefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "member_id", updatable = false)
    private UUID memberId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "token_hash", updatable = false, length = 64)
    private String tokenHash;

    @Column(name = "expires_at", updatable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    protected MemberRefreshToken() {
        // for JPA
    }

    MemberRefreshToken(UUID memberId, String tokenHash, Instant expiresAt) {
        this.memberId = memberId;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }

    UUID getMemberId() { return memberId; }
}
