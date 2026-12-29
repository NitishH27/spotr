package com.spotr.member;

import java.time.LocalDate;

import com.spotr.plan.DurationUnit;

/**
 * The date rules for memberships (ARCHITECTURE.md §5, PRD-002 §5.8–5.10). Pure functions: no database, no clock,
 * so every rule can be unit-tested with exact dates.
 */
public final class MembershipDates {

    /** How far after the default start a membership may begin (grill Q5). */
    static final int MAX_DAYS_AHEAD = 30;

    private MembershipDates() {
    }

    /**
     * The last day of the membership, inclusive.
     * 15 Jan + 1 month → 14 Feb. 31 Jan + 1 month → 27 Feb (28 Feb in a leap year): plusMonths lands on the
     * last day of a shorter month, then we step back one day.
     */
    public static LocalDate endDate(LocalDate start, int count, DurationUnit unit) {
        LocalDate next = unit == DurationUnit.MONTHS ? start.plusMonths(count) : start.plusDays(count);
        return next.minusDays(1);
    }

    /** Where the start date box begins: today, or the day after the current plan ends if that's later. */
    public static LocalDate defaultStart(LocalDate today, LocalDate latestEnd) {
        if (latestEnd == null || latestEnd.isBefore(today)) {
            return today;
        }
        return latestEnd.plusDays(1);
    }

    /**
     * Checks a chosen start date. Returns a message to show under the field, or null if it's fine.
     * Past dates are allowed (moving members over from a register, grill Q5); there must be no overlap with the
     * member's latest plan (grill Q11); and it can't be more than 30 days after the default start.
     */
    public static String startProblem(LocalDate start, LocalDate today, LocalDate latestEnd) {
        if (latestEnd != null && !start.isAfter(latestEnd)) {
            return "start after the current plan ends";
        }
        if (start.isAfter(defaultStart(today, latestEnd).plusDays(MAX_DAYS_AHEAD))) {
            return "pick a start date within " + MAX_DAYS_AHEAD + " days";
        }
        return null;
    }
}
