package com.spotr.payment;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.spotr.common.ApiException;
import com.spotr.config.TimeConfig;
import com.spotr.member.MemberDtos.MemberDetail;
import com.spotr.member.MemberService;
import com.spotr.member.Membership;
import com.spotr.payment.PaymentDtos.DuePage;
import com.spotr.payment.PaymentDtos.DueRow;
import com.spotr.payment.PaymentDtos.FeeSummary;
import com.spotr.payment.PaymentDtos.PaymentRequest;
import com.spotr.payment.PaymentDtos.PaymentRow;
import com.spotr.payment.PaymentRepository.DueTotalView;
import com.spotr.payment.PaymentRepository.MonthTotalView;

/** Recording and voiding payments, the dues list and the monthly collection (PRD-003). Gym id always from the token. */
@Service
public class PaymentService {

    static final int PAGE_SIZE = 50;

    private final PaymentRepository payments;
    private final MemberService memberService;
    private final Clock clock;

    public PaymentService(PaymentRepository payments, MemberService memberService, Clock clock) {
        this.payments = payments;
        this.memberService = memberService;
        this.clock = clock;
    }

    /** Records a payment against one membership, then returns the refreshed member page. */
    @Transactional
    public MemberDetail record(UUID gymId, UUID staffId, UUID memberId, UUID membershipId, PaymentRequest req) {
        // locked: a double-tap on "record" waits here, then sees the first payment in the balance
        Membership membership = memberService.membershipForUpdate(gymId, memberId, membershipId);
        LocalDate today = TimeConfig.gymToday(clock);
        LocalDate paidOn = req.paidOn() != null ? req.paidOn() : today;
        long balance = membership.dueMinor() - payments.paidFor(gymId, membershipId);
        PaymentRules.check(req.amountMinor(), paidOn, balance, today);
        payments.save(new Payment(gymId, membershipId, memberId, req.amountMinor(), req.method(), paidOn, req.note(), staffId));
        return memberService.get(gymId, memberId);
    }

    /** Voids a wrong payment (kept, but no longer counted). Voiding twice is refused. */
    @Transactional
    public MemberDetail voidPayment(UUID gymId, UUID staffId, UUID paymentId, String reason) {
        Payment payment = payments.findByIdAndGymId(paymentId, gymId)
            .orElseThrow(() -> ApiException.notFound("payment not found"));
        if (payment.isVoided()) {
            throw ApiException.conflict(null, "this payment is already voided");
        }
        payment.markVoided(staffId, reason, clock.instant());
        return memberService.get(gymId, payment.getMemberId());
    }

    @Transactional(readOnly = true)
    public DuePage dues(UUID gymId, int page) {
        int safePage = Math.max(page, 0);
        List<DueRow> rows = payments.dues(gymId, safePage * PAGE_SIZE, PAGE_SIZE).stream()
            .map(r -> new DueRow(r.getMembershipId(), r.getMemberId(), r.getName(), r.getPhone(), r.getPlanName(),
                r.getStartDate(), r.getEndDate(), r.getDueMinor(), r.getPaidMinor(), r.getDueMinor() - r.getPaidMinor()))
            .toList();
        return new DuePage(rows, payments.dueTotals(gymId).getCount(), safePage, PAGE_SIZE);
    }

    /** Collection for one calendar month (default: this month in the gym's timezone) plus everything still due. */
    @Transactional(readOnly = true)
    public FeeSummary summary(UUID gymId, String month) {
        YearMonth ym = parseMonth(month);
        MonthTotalView t = payments.monthTotals(gymId, ym.atDay(1), ym.plusMonths(1).atDay(1));
        DueTotalView due = payments.dueTotals(gymId);
        return new FeeSummary(ym, t.getTotalMinor(), t.getUpiMinor(), t.getCashMinor(), due.getBalanceMinor(), due.getCount());
    }

    @Transactional(readOnly = true)
    public List<PaymentRow> monthPayments(UUID gymId, String month) {
        YearMonth ym = parseMonth(month);
        return payments.monthPayments(gymId, ym.atDay(1), ym.plusMonths(1).atDay(1)).stream()
            .map(r -> new PaymentRow(r.getId(), r.getMemberId(), r.getName(), r.getPlanName(), r.getAmountMinor(),
                r.getMethod(), r.getPaidOn(), Boolean.TRUE.equals(r.getVoided())))
            .toList();
    }

    /** "2026-12" â†’ December 2026; blank â†’ this month at the gym. */
    private YearMonth parseMonth(String month) {
        if (month == null || month.isBlank()) {
            return YearMonth.from(TimeConfig.gymToday(clock));
        }
        try {
            return YearMonth.parse(month);
        } catch (DateTimeParseException e) {
            throw ApiException.badRequest("month", "use a month like 2026-12");
        }
    }
}
