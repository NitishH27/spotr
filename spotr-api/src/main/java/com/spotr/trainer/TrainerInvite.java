package com.spotr.trainer;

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

/** A single-use, 7-day link that lets one trainer join one gym (table `trainer_invites`, PRD-006 Q1–Q2). */
@Entity
@Table(name = "trainer_invites")
public class TrainerInvite {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "gym_id", updatable = false)
    private UUID gymId;

    @Column(updatable = false)
    private String name;

    @Column(updatable = false)
    private String phone;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "token_hash", updatable = false, length = 64)
    private String tokenHash;

    @Column(name = "expires_at", updatable = false)
    private Instant expiresAt;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    protected TrainerInvite() {
        // for JPA
    }

    TrainerInvite(UUID gymId, String name, String phone, String tokenHash, Instant expiresAt, UUID createdBy) {
        this.gymId = gymId;
        this.name = name;
        this.phone = phone;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.createdBy = createdBy;
    }

    boolean usable(Instant now) {
        return acceptedAt == null && now.isBefore(expiresAt);
    }

    void accept(Instant now) {
        acceptedAt = now;
    }

    UUID getGymId() { return gymId; }
    String getName() { return name; }
    String getPhone() { return phone; }
    Instant getExpiresAt() { return expiresAt; }
    UUID getId() { return id; }
}
