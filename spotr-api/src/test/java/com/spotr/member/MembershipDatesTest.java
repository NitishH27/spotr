package com.spotr.member;

import static com.spotr.plan.DurationUnit.DAYS;
import static com.spotr.plan.DurationUnit.MONTHS;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class MembershipDatesTest {

    static LocalDate d(String iso) {
        return LocalDate.parse(iso);
    }

    @Test
    void monthPlansEndTheDayBeforeTheSameDateNextMonth() {
        assertThat(MembershipDates.endDate(d("2027-01-15"), 1, MONTHS)).isEqualTo(d("2027-02-14"));
        assertThat(MembershipDates.endDate(d("2027-01-15"), 3, MONTHS)).isEqualTo(d("2027-04-14"));
        assertThat(MembershipDates.endDate(d("2027-01-15"), 12, MONTHS)).isEqualTo(d("2028-01-14"));
        assertThat(MembershipDates.endDate(d("2027-01-01"), 1, MONTHS)).isEqualTo(d("2027-01-31"));
    }

    @Test
    void monthEndStartsFollowLocalDate() {
        // 31 Jan + 1 month = 28 Feb (no 31 Feb), minus a day = 27 Feb
        assertThat(MembershipDates.endDate(d("2027-01-31"), 1, MONTHS)).isEqualTo(d("2027-02-27"));
        // leap year: 31 Jan + 1 month = 29 Feb, minus a day = 28 Feb
        assertThat(MembershipDates.endDate(d("2028-01-31"), 1, MONTHS)).isEqualTo(d("2028-02-28"));
        assertThat(MembershipDates.endDate(d("2028-02-29"), 12, MONTHS)).isEqualTo(d("2029-02-27"));
    }

    @Test
    void dayPlansCountTheStartDay() {
        assertThat(MembershipDates.endDate(d("2027-01-15"), 1, DAYS)).isEqualTo(d("2027-01-15"));
        assertThat(MembershipDates.endDate(d("2027-01-15"), 7, DAYS)).isEqualTo(d("2027-01-21"));
        assertThat(MembershipDates.endDate(d("2027-01-01"), 365, DAYS)).isEqualTo(d("2027-12-31"));
        assertThat(MembershipDates.endDate(d("2028-02-28"), 2, DAYS)).isEqualTo(d("2028-02-29"));
    }

    @Test
    void defaultStartIsTodayOrTheDayAfterTheCurrentPlan() {
        LocalDate today = d("2027-03-10");
        assertThat(MembershipDates.defaultStart(today, null)).isEqualTo(today);
        assertThat(MembershipDates.defaultStart(today, d("2027-02-01"))).isEqualTo(today);          // expired
        assertThat(MembershipDates.defaultStart(today, d("2027-03-10"))).isEqualTo(d("2027-03-11")); // ends today
        assertThat(MembershipDates.defaultStart(today, d("2027-04-30"))).isEqualTo(d("2027-05-01")); // renewing early
    }

    @Test
    void startDateRules() {
        LocalDate today = d("2027-03-10");
        // no plan yet: any past date, up to 30 days ahead
        assertThat(MembershipDates.startProblem(d("2026-01-01"), today, null)).isNull();
        assertThat(MembershipDates.startProblem(d("2027-04-09"), today, null)).isNull();
        assertThat(MembershipDates.startProblem(d("2027-04-10"), today, null)).isEqualTo("pick a start date within 30 days");
        // has a plan ending 30 april: must start after it, at most 30 days after 1 may
        assertThat(MembershipDates.startProblem(d("2027-04-30"), today, d("2027-04-30")))
            .isEqualTo("start after the current plan ends");
        assertThat(MembershipDates.startProblem(d("2027-05-01"), today, d("2027-04-30"))).isNull();
        assertThat(MembershipDates.startProblem(d("2027-05-31"), today, d("2027-04-30"))).isNull();
        assertThat(MembershipDates.startProblem(d("2027-06-01"), today, d("2027-04-30"))).isNotNull();
        // expired in january: a start in february (in the past, after the old end) is fine
        assertThat(MembershipDates.startProblem(d("2027-02-01"), today, d("2027-01-31"))).isNull();
    }
}
