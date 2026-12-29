package com.spotr.payment;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Payments, plus the dues and monthly-collection SQL (PRD-003 Q21). Every query filters by gym. */
public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    // SELECT * FROM payments WHERE id = ? AND gym_id = ?
    Optional<Payment> findByIdAndGymId(UUID id, UUID gymId);

    // SELECT * FROM payments WHERE gym_id = ? AND membership_id IN (?, ?, …) ORDER BY paid_on DESC, created_at DESC
    List<Payment> findAllByGymIdAndMembershipIdInOrderByPaidOnDescCreatedAtDesc(UUID gymId, Collection<UUID> membershipIds);

    // SELECT 1 FROM payments WHERE gym_id = ? AND membership_id = ?   (voided ones count too)
    boolean existsByGymIdAndMembershipId(UUID gymId, UUID membershipId);

    /** JPQL (queries Java entities, not tables): total of the membership's non-voided payments, 0 if none. */
    @Query("""
        select coalesce(sum(p.amountMinor), 0) from Payment p
        where p.gymId = :gymId and p.membershipId = :membershipId and p.voidedAt is null
        """)
    long paidFor(@Param("gymId") UUID gymId, @Param("membershipId") UUID membershipId);

    /**
     * Every membership of the gym with something left to pay. CROSS APPLY runs the SUM once per membership
     * (an aggregate with no GROUP BY always returns exactly one row, so no membership is dropped).
     */
    String DUES = """
        FROM memberships ms
        JOIN members m ON m.id = ms.member_id AND m.gym_id = ms.gym_id
        CROSS APPLY (
            SELECT COALESCE(SUM(p.amount_minor), 0) AS amount
            FROM payments p
            WHERE p.gym_id = ms.gym_id AND p.membership_id = ms.id AND p.voided_at IS NULL
        ) paid
        WHERE ms.gym_id = :gymId
          AND m.archived = 0
          AND ms.price_minor + ms.joining_fee_minor - ms.discount_minor > paid.amount
        """;

    interface DueRowView {
        UUID getMembershipId();
        UUID getMemberId();
        String getName();
        String getPhone();
        String getPlanName();
        LocalDate getStartDate();
        LocalDate getEndDate();
        Long getDueMinor();
        Long getPaidMinor();
    }

    @Query(nativeQuery = true, value = """
        SELECT ms.id AS membershipId, m.id AS memberId, m.name, m.phone, ms.plan_name AS planName,
               ms.start_date AS startDate, ms.end_date AS endDate,
               ms.price_minor + ms.joining_fee_minor - ms.discount_minor AS dueMinor,
               paid.amount AS paidMinor
        """ + DUES + """
        ORDER BY ms.start_date, m.name, ms.id
        OFFSET :offset ROWS FETCH NEXT :size ROWS ONLY
        """)
    List<DueRowView> dues(@Param("gymId") UUID gymId, @Param("offset") int offset, @Param("size") int size);

    interface DueTotalView {
        Long getCount();
        Long getBalanceMinor();
    }

    @Query(nativeQuery = true, value = """
        SELECT COUNT(*) AS count,
               COALESCE(SUM(ms.price_minor + ms.joining_fee_minor - ms.discount_minor - paid.amount), 0) AS balanceMinor
        """ + DUES)
    DueTotalView dueTotals(@Param("gymId") UUID gymId);

    interface MonthTotalView {
        Long getTotalMinor();
        Long getUpiMinor();
        Long getCashMinor();
    }

    /** One month's collection, split by method. Voided payments don't count. [from, to) = the month's dates. */
    @Query(nativeQuery = true, value = """
        SELECT COALESCE(SUM(p.amount_minor), 0) AS totalMinor,
               COALESCE(SUM(CASE WHEN p.method = 'UPI'  THEN p.amount_minor END), 0) AS upiMinor,
               COALESCE(SUM(CASE WHEN p.method = 'CASH' THEN p.amount_minor END), 0) AS cashMinor
        FROM payments p
        WHERE p.gym_id = :gymId AND p.voided_at IS NULL AND p.paid_on >= :from AND p.paid_on < :to
        """)
    MonthTotalView monthTotals(@Param("gymId") UUID gymId, @Param("from") LocalDate from, @Param("to") LocalDate to);

    interface PaymentRowView {
        UUID getId();
        UUID getMemberId();
        String getName();
        String getPlanName();
        Long getAmountMinor();
        String getMethod();
        LocalDate getPaidOn();
        Boolean getVoided();
    }

    /** One month's payments, newest first, voided ones included (the screen strikes them through). */
    @Query(nativeQuery = true, value = """
        SELECT p.id, p.member_id AS memberId, m.name,
               COALESCE(ms.plan_name, N'PT · ' + st.name) AS planName, p.amount_minor AS amountMinor,
               p.method, p.paid_on AS paidOn, CAST(CASE WHEN p.voided_at IS NULL THEN 0 ELSE 1 END AS BIT) AS voided
        FROM payments p
        JOIN members m ON m.id = p.member_id AND m.gym_id = p.gym_id
        LEFT JOIN memberships ms ON ms.id = p.membership_id AND ms.gym_id = p.gym_id   -- membership payments
        LEFT JOIN pt_packages pp ON pp.id = p.pt_package_id AND pp.gym_id = p.gym_id    -- PT payments (PRD-006)
        LEFT JOIN staff st ON st.id = pp.trainer_id
        WHERE p.gym_id = :gymId AND p.paid_on >= :from AND p.paid_on < :to
        ORDER BY p.paid_on DESC, p.created_at DESC
        """)
    List<PaymentRowView> monthPayments(@Param("gymId") UUID gymId, @Param("from") LocalDate from, @Param("to") LocalDate to);
}
