package com.spotr.lead;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.spotr.common.IndianMobile;
import com.spotr.gym.OpeningHours;
import com.spotr.plan.DurationUnit;
import com.spotr.common.Colours;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class LeadDtos {

    private LeadDtos() {
    }

    /** What anyone can see at /g/<slug>. Deliberately no UPI ID, check-in code or member data (Q4). */
    public record PublicGym(String name, String slug, String addressLine, String area, String city, String pincode,
                            String contactPhone, OpeningHours openingHours, List<PublicPlan> plans, Colours colours) {
    }

    public record PublicPlan(String name, int durationCount, DurationUnit durationUnit, long priceMinor) {
    }

    /** The free-trial form. {@code website} is a honeypot: people never see it, bots fill it in (Q6). */
    public record TrialRequest(
        @NotBlank(message = "enter your name") @Size(min = 2, max = 50, message = "use 2 to 50 characters") String name,
        @NotBlank(message = "enter your mobile number") @IndianMobile String phone,
        @NotNull(message = "pick a day") LocalDate preferredDate,
        @Size(max = 200, message = "keep it under 200 characters") String note,
        String website) {
    }

    public record LeadDto(UUID id, String name, String phone, LocalDate preferredDate, String note, LeadStatus status,
                          Instant createdAt) {
        static LeadDto of(Lead l) {
            return new LeadDto(l.getId(), l.getName(), l.getPhone(), l.getPreferredDate(), l.getNote(), l.getStatus(),
                l.getCreatedAt());
        }
    }

    public record StatusRequest(@NotNull(message = "pick a status") LeadStatus status) {
    }

    public record LeadSummary(long newCount) {
    }
}
