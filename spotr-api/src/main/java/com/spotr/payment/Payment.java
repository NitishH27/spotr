package com.spotr.payment;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Money received for one membership (table `payments`). Never edited and never deleted: a mistake is
 * {@linkplain #markVoided voided} with a reason, so the money trail stays complete (PRD-003 Q9).
 */
@Entity
@Table(name = "payments")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "gym_id", updatable = false)
    private UUID gymId;

    @Column(name = "membership_id", updatable = false)
    private UUID membershipId;

    @Column(name = "pt_package_id", updatable = false)
    private UUID ptPackageId;        // set instead of membershipId for PT payments (PRD-006 Q11)

    @Column(name = "member_id", updatable = false)
    private UUID memberId;

    @Column(name = "amount_minor", updatable = false)
    private long amountMinor;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private PaymentMethod method;

    @Column(name = "paid_on", updatable = false)
    private LocalDate paidOn;

    @Column(updatable = false)
    private String note;

    @Column(name = "recorded_by", updatable = false)
    private UUID recordedBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @Column(name = "voided_at")
    private Instant voidedAt;

    @Column(name = "voided_by")
    private UUID voidedBy;

    @Column(name = "void_reason")
    private String voidReason;

    protected Payment() {
        // for JPA
    }

    public Payment(UUID gymId, UUID membershipId, UUID memberId, long amountMinor, PaymentMethod method,
                   LocalDate paidOn, String note, UUID recordedBy) {
        this.gymId = gymId;
        this.membershipId = membershipId;
        this.memberId = memberId;
        this.amountMinor = amountMinor;
        this.method = method;
        this.paidOn = paidOn;
        this.note = note;
        this.recordedBy = recordedBy;
    }

    /** A PT package paid upfront (PRD-006 Q8): points at the package instead of a membership. */
    public static Payment forPtPackage(UUID gymId, UUID ptPackageId, UUID memberId, long amountMinor, PaymentMethod method,
                                       LocalDate paidOn, UUID recordedBy) {
        Payment p = new Payment(gymId, null, memberId, amountMinor, method, paidOn, null, recordedBy);
        p.ptPackageId = ptPackageId;
        return p;
    }

    void markVoided(UUID staffId, String reason, Instant now) {
        this.voidedAt = now;
        this.voidedBy = staffId;
        this.voidReason = reason;
    }

    public UUID getId() { return id; }
    public UUID getMembershipId() { return membershipId; }
    public UUID getPtPackageId() { return ptPackageId; }
    public UUID getMemberId() { return memberId; }
    public long getAmountMinor() { return amountMinor; }
    public PaymentMethod getMethod() { return method; }
    public LocalDate getPaidOn() { return paidOn; }
    public String getNote() { return note; }
    public boolean isVoided() { return voidedAt != null; }
    public String getVoidReason() { return voidReason; }
}
