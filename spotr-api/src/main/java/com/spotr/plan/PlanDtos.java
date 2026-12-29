package com.spotr.plan;

import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class PlanDtos {

    private PlanDtos() {
    }

    /** Body of POST /plans and PUT /plans/{id}. The unit-specific maximum (365 days / 24 months) is checked in the service. */
    public record PlanRequest(
        @NotBlank(message = "enter a plan name") @Size(min = 2, max = 40, message = "use 2 to 40 characters") String name,
        @NotNull(message = "enter how long it lasts") @Min(value = 1, message = "at least 1") Integer durationCount,
        @NotNull(message = "pick days or months") DurationUnit durationUnit,
        @NotNull(message = "enter a price")
        @Min(value = 0, message = "the price can't be negative")
        @Max(value = 100_000_000L, message = "₹10,00,000 at most") Long priceMinor) {

        public PlanRequest {
            name = name == null ? null : name.strip();
        }
    }

    public record PlanDto(UUID id, String name, int durationCount, DurationUnit durationUnit, long priceMinor, boolean archived) {

        static PlanDto from(Plan p) {
            return new PlanDto(p.getId(), p.getName(), p.getDurationCount(), p.getDurationUnit(), p.getPriceMinor(), p.isArchived());
        }
    }
}
