package com.spotr.pt;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One PT session used from a package (table `pt_sessions`). Only today's can be deleted (Q10). */
@Entity
@Table(name = "pt_sessions")
public class PtSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "gym_id", updatable = false)
    private UUID gymId;

    @Column(name = "package_id", updatable = false)
    private UUID packageId;

    @Column(name = "session_on", updatable = false)
    private LocalDate sessionOn;

    @Column(name = "logged_by", updatable = false)
    private UUID loggedBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    protected PtSession() {
        // for JPA
    }

    PtSession(UUID gymId, UUID packageId, LocalDate sessionOn, UUID loggedBy) {
        this.gymId = gymId;
        this.packageId = packageId;
        this.sessionOn = sessionOn;
        this.loggedBy = loggedBy;
    }

    public UUID getId() { return id; }
    public UUID getPackageId() { return packageId; }
    public LocalDate getSessionOn() { return sessionOn; }
}
