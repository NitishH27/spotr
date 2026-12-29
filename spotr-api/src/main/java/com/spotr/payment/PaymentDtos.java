package com.spotr.payment;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class PaymentDtos {

    private PaymentDtos() {
    }

    /** A payment being recorded. No date = today (gym timezone). */
    public record PaymentRequest(
        @NotNull(message = "enter the amount") @Min(value = 100, message = "at least ₹1")
        @Max(value = 100_000_000L, message = "₹10,00,000 at most") Long amountMinor,
        @NotNull(message = "pick UPI or cash") PaymentMethod method,
        LocalDate paidOn,
        @Size(max = 200, message = "200 characters at most") String note) {

        public PaymentRequest {
            note = note == null || note.isBlank() ? null : note.strip();
        }
    }

    public record VoidRequest(@NotBlank(message = "say why it's being voided") @Size(max = 200, message = "200 characters at most") String reason) {
        public VoidRequest {
            reason = reason == null ? null : reason.strip();
        }
    }

    /** One payment as the member page shows it. */
    public record PaymentDto(UUID id, long amountMinor, PaymentMethod method, LocalDate paidOn, String note,
                             boolean voided, String voidReason) {

        public static PaymentDto from(Payment p) {
            return new PaymentDto(p.getId(), p.getAmountMinor(), p.getMethod(), p.getPaidOn(), p.getNote(), p.isVoided(), p.getVoidReason());
        }
    }

    public record DueRow(UUID membershipId, UUID memberId, String name, String phone, String planName,
                         LocalDate startDate, LocalDate endDate, long dueMinor, long paidMinor, long balanceMinor) {
    }

    public record DuePage(List<DueRow> items, long total, int page, int pageSize) {
    }

    public record FeeSummary(YearMonth month, long collectedMinor, long upiMinor, long cashMinor, long dueMinor, long dueCount) {
    }

    public record PaymentRow(UUID id, UUID memberId, String name, String planName, long amountMinor, String method,
                             LocalDate paidOn, boolean voided) {
    }
}
