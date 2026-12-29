package com.spotr.attendance;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AttendanceDtos {

    private AttendanceDtos() {
    }

    /** What the poster QR sends when a member scans it. */
    public record CheckInRequest(@NotBlank(message = "scan the gym's QR to check in") @Size(max = 16) String code) {
    }

    public record CheckInResult(boolean alreadyCheckedIn, Instant checkedInAt, long visitsThisMonth) {
    }

    public record TodayRow(UUID memberId, String name, Instant checkedInAt, String source) {
    }

    public record Today(LocalDate day, int count, List<TodayRow> items) {
    }

    public record Code(String code) {
    }
}
