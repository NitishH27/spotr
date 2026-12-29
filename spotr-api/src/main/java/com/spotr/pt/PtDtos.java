package com.spotr.pt;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.spotr.payment.PaymentMethod;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public final class PtDtos {

    private PtDtos() {
    }

    /** Selling a PT package; it's paid upfront with {@code method} (PRD-006 Q8). No start date = today. */
    public record SellRequest(
        @NotNull(message = "pick a trainer") UUID trainerId,
        @NotNull(message = "enter the number of sessions") @Min(value = 1, message = "at least 1") @Max(value = 200, message = "200 at most") Integer sessions,
        @NotNull(message = "enter a price") @Min(value = 0, message = "can't be negative") @Max(value = 100_000_000L, message = "₹10,00,000 at most") Long priceMinor,
        LocalDate startDate,
        @NotNull(message = "pick UPI or cash") PaymentMethod method) {
    }

    public record PtSessionDto(UUID id, LocalDate sessionOn) {
    }

    /** A package on the member page: sessions used/total and the sessions themselves (newest first). */
    public record PtPackageDto(UUID id, UUID trainerId, String trainerName, int sessionsTotal, int sessionsUsed,
                               long priceMinor, LocalDate startDate, List<PtSessionDto> sessions) {
    }

    /** One row of a trainer's "my clients". */
    public record MyClientRow(UUID packageId, UUID memberId, String memberName, int sessionsTotal, int sessionsUsed, LocalDate startDate) {
    }
}
