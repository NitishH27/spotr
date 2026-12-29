package com.spotr.memberauth;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One sign-in code sent (or not, for unknown numbers) to a phone (table `member_otps`, PRD-004 §5.1–5.2). */
@Entity
@Table(name = "member_otps")
public class MemberOtp {

    static final int MAX_ATTEMPTS = 5;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(updatable = false)
    private String phone;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "code_hash", updatable = false, length = 64)
    private String codeHash;

    @Column(name = "expires_at", updatable = false)
    private Instant expiresAt;

    private int attempts;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    @Column(name = "request_ip", updatable = false)
    private String requestIp;

    // set from the injected Clock (not @CreationTimestamp) so tests can control time for the 30 s / 1 hour limits
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    protected MemberOtp() {
        // for JPA
    }

    MemberOtp(String phone, String codeHash, Instant now, Instant expiresAt, String requestIp) {
        this.phone = phone;
        this.requestIp = requestIp;
        this.codeHash = codeHash;
        this.createdAt = now;
        this.expiresAt = expiresAt;
    }

    /** Can this code still be tried? Not used, not expired, fewer than 5 tries (each try counts, PRD-004 review fix). */
    boolean usable(Instant now) {
        return consumedAt == null && now.isBefore(expiresAt) && attempts < MAX_ATTEMPTS;
    }

    void consume(Instant now) {
        consumedAt = now;
    }

    UUID getId() { return id; }
    String getCodeHash() { return codeHash; }
    Instant getCreatedAt() { return createdAt; }
}
