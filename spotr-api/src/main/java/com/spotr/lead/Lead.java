package com.spotr.lead;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A free-trial request from the public gym page (PRD-007). Only the status ever changes. */
@Entity
@Table(name = "leads")
public class Lead {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "gym_id", updatable = false)
    private UUID gymId;

    @Column(updatable = false)
    private String name;

    @Column(updatable = false)
    private String phone;

    @Column(name = "preferred_date", updatable = false)
    private LocalDate preferredDate;

    @Column(updatable = false)
    private String note;

    @Enumerated(EnumType.STRING)
    private LeadStatus status;

    @Column(name = "request_ip", updatable = false)
    private String requestIp;

    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    protected Lead() {
        // for JPA
    }

    Lead(UUID gymId, String name, String phone, LocalDate preferredDate, String note, Instant now, String requestIp) {
        this.gymId = gymId;
        this.requestIp = requestIp;
        this.name = name;
        this.phone = phone;
        this.preferredDate = preferredDate;
        this.note = note;
        this.status = LeadStatus.NEW;
        this.createdAt = now;
        this.updatedAt = now;
    }

    void setStatus(LeadStatus status, Instant now) {
        this.status = status;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getPhone() { return phone; }
    public LocalDate getPreferredDate() { return preferredDate; }
    public String getNote() { return note; }
    public LeadStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
