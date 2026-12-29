package com.spotr.plan;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** A membership product the gym sells, e.g. "monthly ₹1,200" (table `plans`). */
@Entity
@Table(name = "plans")
public class Plan {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "gym_id", updatable = false)
    private UUID gymId;

    private String name;

    @Column(name = "duration_count")
    private short durationCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "duration_unit")
    private DurationUnit durationUnit;

    @Column(name = "price_minor")
    private long priceMinor;

    private boolean archived;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    @Version
    private int version;

    protected Plan() {
        // for JPA
    }

    Plan(UUID gymId) {
        this.gymId = gymId;
    }

    void setDetails(String name, int durationCount, DurationUnit durationUnit, long priceMinor) {
        this.name = name;
        this.durationCount = (short) durationCount;
        this.durationUnit = durationUnit;
        this.priceMinor = priceMinor;
    }

    void setArchived(boolean archived) {
        this.archived = archived;
    }

    public UUID getId() { return id; }
    public UUID getGymId() { return gymId; }
    public String getName() { return name; }
    public int getDurationCount() { return durationCount; }
    public DurationUnit getDurationUnit() { return durationUnit; }
    public long getPriceMinor() { return priceMinor; }
    public boolean isArchived() { return archived; }
}
