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

/** A member's personal-training package with one trainer: N sessions for a price, paid upfront (PRD-006 Q7–Q8). */
@Entity
@Table(name = "pt_packages")
public class PtPackage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "gym_id", updatable = false)
    private UUID gymId;

    @Column(name = "member_id", updatable = false)
    private UUID memberId;

    @Column(name = "trainer_id", updatable = false)
    private UUID trainerId;

    @Column(name = "sessions_total", updatable = false)
    private short sessionsTotal;

    @Column(name = "price_minor", updatable = false)
    private long priceMinor;

    @Column(name = "start_date", updatable = false)
    private LocalDate startDate;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    protected PtPackage() {
        // for JPA
    }

    PtPackage(UUID gymId, UUID memberId, UUID trainerId, int sessionsTotal, long priceMinor, LocalDate startDate, UUID createdBy) {
        this.gymId = gymId;
        this.memberId = memberId;
        this.trainerId = trainerId;
        this.sessionsTotal = (short) sessionsTotal;
        this.priceMinor = priceMinor;
        this.startDate = startDate;
        this.createdBy = createdBy;
    }

    public UUID getId() { return id; }
    public UUID getMemberId() { return memberId; }
    public UUID getTrainerId() { return trainerId; }
    public int getSessionsTotal() { return sessionsTotal; }
    public long getPriceMinor() { return priceMinor; }
    public LocalDate getStartDate() { return startDate; }
}
