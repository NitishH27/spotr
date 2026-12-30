package com.spotr.member;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.spotr.common.IndianMobile;
import com.spotr.gym.GymDtos.GymDto;
import com.spotr.payment.PaymentMethod;
import com.spotr.pt.PtDtos.PtPackageDto;
import com.spotr.payment.PaymentDtos.PaymentDto;
import com.spotr.payment.PaymentDtos.PaymentRequest;
import com.spotr.plan.DurationUnit;
import com.spotr.common.Colours;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;

public final class MemberDtos {

    private MemberDtos() {
    }

    /**
     * Body of POST /members (may include a first membership) and PUT /members/{id} (details only: a
     * {@code membership} sent with PUT is ignored; use POST /members/{id}/memberships).
     */
    public record MemberRequest(
        @NotBlank(message = "enter the member's name") @Size(max = 60, message = "60 characters at most") String name,
        @NotBlank(message = "enter their mobile number") @IndianMobile String phone,
        Gender gender,
        @Past(message = "date of birth must be in the past") LocalDate dateOfBirth,
        @IndianMobile String emergencyPhone,
        @Size(max = 500, message = "500 characters at most") String notes,
        @Valid MembershipRequest membership) {

        public MemberRequest {
            name = name == null ? null : name.strip();
            emergencyPhone = emergencyPhone == null || emergencyPhone.isBlank() ? null : emergencyPhone;
            notes = notes == null || notes.isBlank() ? null : notes.strip();
        }
    }

    /**
     * "Put this member on this plan." No start date = the default (today, or the day after the current plan ends).
     * Optional joining fee and discount (PRD-003 Q5, Q6) and a payment taken at the same time (PRD-003 Q10).
     */
    public record MembershipRequest(
        @NotNull(message = "pick a plan") UUID planId,
        LocalDate startDate,
        @Min(value = 0, message = "can't be negative") @Max(value = 100_000_000L, message = "₹10,00,000 at most") Long joiningFeeMinor,
        @Min(value = 0, message = "can't be negative") @Max(value = 100_000_000L, message = "₹10,00,000 at most") Long discountMinor,
        @Valid PaymentRequest payment) {

        public MembershipRequest(UUID planId, LocalDate startDate) {
            this(planId, startDate, null, null, null);
        }
    }

    /**
     * One membership with its money (PRD-003 §5.2). due = price + joining fee − discount; paid = non-voided payments;
     * balance = due − paid. paymentStatus: PAID / PARTLY_PAID / UNPAID. {@code payments} newest first, voided included.
     */
    public record MembershipDto(UUID id, UUID planId, String planName, int durationCount, DurationUnit durationUnit,
                                long priceMinor, LocalDate startDate, LocalDate endDate,
                                long joiningFeeMinor, long discountMinor, long dueMinor, long paidMinor, long balanceMinor,
                                String paymentStatus, List<PaymentDto> payments) {

        static MembershipDto from(Membership m, List<PaymentDto> payments) {
            long paid = payments.stream().filter(p -> !p.voided()).mapToLong(PaymentDto::amountMinor).sum();
            long due = m.dueMinor();
            String status = paid >= due ? "PAID" : paid > 0 ? "PARTLY_PAID" : "UNPAID";
            return new MembershipDto(m.getId(), m.getPlanId(), m.getPlanName(), m.getDurationCount(), m.getDurationUnit(),
                m.getPriceMinor(), m.getStartDate(), m.getEndDate(), m.getJoiningFeeMinor(), m.getDiscountMinor(),
                due, paid, due - paid, status, payments);
        }
    }

    /** Everything the member page shows. {@code memberships} is newest first; {@code status} comes from the SQL. */
    public record MemberDetail(UUID id, String name, String phone, Gender gender, LocalDate dateOfBirth,
                               String emergencyPhone, String notes, boolean archived, String status,
                               List<MembershipDto> memberships, LocalDate lastVisit, long visitsThisMonth,
                               boolean checkedInToday, List<PtPackageDto> ptPackages) {
    }

    /** A member with a running plan who hasn't come lately (PRD-005 Q6). lastVisit null = never came. */
    public record InactiveRow(UUID id, String name, String phone, String status, LocalDate lastVisit) {
    }

    public record MemberRow(UUID id, String name, String phone, String status, String planName, LocalDate endDate) {
    }

    public record MemberPage(List<MemberRow> items, long total, int page, int pageSize) {
    }

    public record MemberSummary(long active, long expiring, long expired, long noPlan) {
    }

    /** One gym a phone number belongs to, offered at member sign-in (PRD-004 Q2). */
    public record SignInChoice(UUID memberId, UUID gymId, String gymName, String memberName) {
    }

    public record PaymentHistoryRow(long amountMinor, PaymentMethod method, LocalDate paidOn, String planName) {
    }

    /**
     * Everything on the member page (PRD-004 §5.6): the member, their gym, status, latest plan with money,
     * the renewal amount when relevant (Q8), and their counted payments (newest 20, Q12).
     */
    public record MemberHome(String name, String phone, GymDto gym, String status, MembershipDto latest,
                             Long renewMinor, List<PaymentHistoryRow> payments,
                             LocalDate lastVisit, long visitsThisMonth, boolean checkedInToday,
                             Colours colours) {
    }
}
