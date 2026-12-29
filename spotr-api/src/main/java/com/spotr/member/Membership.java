package com.spotr.member;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;

import com.spotr.plan.DurationUnit;
import com.spotr.plan.Plan;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A member on a plan for a date range (table `memberships`). Holds its own copy of the plan's name, duration and
 * price, so editing the plan later never rewrites this record (grill Q3). Never changed after it's created.
 */
@Entity
@Table(name = "memberships")
public class Membership {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "gym_id", updatable = false)
    private UUID gymId;

    @Column(name = "member_id", updatable = false)
    private UUID memberId;

    @Column(name = "plan_id", updatable = false)
    private UUID planId;

    @Column(name = "plan_name", updatable = false)
    private String planName;

    @Column(name = "duration_count", updatable = false)
    private short durationCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "duration_unit", updatable = false)
    private DurationUnit durationUnit;

    @Column(name = "price_minor", updatable = false)
    private long priceMinor;

    @Column(name = "joining_fee_minor", updatable = false)
    private long joiningFeeMinor;     // PRD-003 Q5

    @Column(name = "discount_minor", updatable = false)
    private long discountMinor;       // PRD-003 Q6

    @Column(name = "start_date", updatable = false)
    private LocalDate startDate;

    @Column(name = "end_date", updatable = false)
    private LocalDate endDate;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    protected Membership() {
        // for JPA
    }

    /** Copies the plan as it is right now and works out the end date. */
    Membership(Member member, Plan plan, LocalDate startDate, long joiningFeeMinor, long discountMinor, UUID createdBy) {
        this.gymId = member.getGymId();
        this.memberId = member.getId();
        this.planId = plan.getId();
        this.planName = plan.getName();
        this.durationCount = (short) plan.getDurationCount();
        this.durationUnit = plan.getDurationUnit();
        this.priceMinor = plan.getPriceMinor();
        this.joiningFeeMinor = joiningFeeMinor;
        this.discountMinor = discountMinor;
        this.startDate = startDate;
        this.endDate = MembershipDates.endDate(startDate, plan.getDurationCount(), plan.getDurationUnit());
        this.createdBy = createdBy;
    }

    public UUID getId() { return id; }
    public UUID getPlanId() { return planId; }
    public String getPlanName() { return planName; }
    public int getDurationCount() { return durationCount; }
    public DurationUnit getDurationUnit() { return durationUnit; }
    public long getPriceMinor() { return priceMinor; }
    public long getJoiningFeeMinor() { return joiningFeeMinor; }
    public long getDiscountMinor() { return discountMinor; }
    public UUID getMemberId() { return memberId; }

    /** What this membership costs in total: price + joining fee − discount (PRD-003 §5.2). */
    public long dueMinor() {
        return priceMinor + joiningFeeMinor - discountMinor;
    }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
}
