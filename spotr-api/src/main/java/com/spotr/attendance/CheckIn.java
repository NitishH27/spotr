package com.spotr.attendance;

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

/** One member's visit on one day (table `check_ins`). Never edited; a mistake made today can be deleted (Q10). */
@Entity
@Table(name = "check_ins")
public class CheckIn {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "gym_id", updatable = false)
    private UUID gymId;

    @Column(name = "member_id", updatable = false)
    private UUID memberId;

    @Column(name = "checked_in_on", updatable = false)
    private LocalDate checkedInOn;

    @Column(name = "checked_in_at", updatable = false)
    private Instant checkedInAt;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private CheckInSource source;

    @Column(name = "recorded_by", updatable = false)
    private UUID recordedBy;

    protected CheckIn() {
        // for JPA
    }

    CheckIn(UUID gymId, UUID memberId, LocalDate on, Instant at, CheckInSource source, UUID recordedBy) {
        this.gymId = gymId;
        this.memberId = memberId;
        this.checkedInOn = on;
        this.checkedInAt = at;
        this.source = source;
        this.recordedBy = recordedBy;
    }

    public Instant getCheckedInAt() { return checkedInAt; }
    public LocalDate getCheckedInOn() { return checkedInOn; }
}
