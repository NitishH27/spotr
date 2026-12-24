package com.spotr.gym;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.spotr.gym.OpeningHours.Day;
import com.spotr.gym.OpeningHours.TimeRange;

class OpeningHoursTest {

    static final Day CLOSED = new Day(false, List.of());

    static OpeningHours everyDay(Day day) {
        return new OpeningHours(day, day, day, day, day, day, day);
    }

    static Day open(String... times) {
        List<TimeRange> ranges = new java.util.ArrayList<>();
        for (int i = 0; i < times.length; i += 2) {
            ranges.add(new TimeRange(times[i], times[i + 1]));
        }
        return new Day(true, ranges);
    }

    @Test
    void acceptsOneOrTwoSeparateRanges() {
        assertThat(everyDay(open("05:30", "11:00")).problem()).isNull();
        assertThat(everyDay(open("16:00", "22:00", "05:30", "11:00")).problem()).isNull();
        assertThat(everyDay(open("00:00", "23:59")).problem()).isNull();
        assertThat(everyDay(CLOSED).problem()).isNull();
    }

    @Test
    void rejectsBadRanges() {
        assertThat(everyDay(open()).problem()).isEqualTo("add opening times for monday");
        assertThat(everyDay(open("05:00", "06:00", "07:00", "08:00", "09:00", "10:00")).problem())
            .isEqualTo("use at most two time ranges on monday");
        assertThat(everyDay(open("11:00", "05:30")).problem()).contains("closing time must be after opening time");
        assertThat(everyDay(open("11:00", "11:00")).problem()).contains("closing time must be after opening time");
        assertThat(everyDay(open("05:30", "11:00", "10:00", "14:00")).problem()).isEqualTo("the times on monday overlap");
    }

    @Test
    void reportsTheDayWithTheProblem() {
        OpeningHours hours = new OpeningHours(open("05:30", "11:00"), CLOSED, CLOSED, CLOSED, CLOSED,
            open("10:00", "09:00"), CLOSED);
        assertThat(hours.problem()).isEqualTo("on saturday, closing time must be after opening time");
    }

    @Test
    void closedDaysDropTheirRanges() {
        Day closedWithLeftovers = new Day(false, List.of(new TimeRange("05:00", "06:00")));
        assertThat(everyDay(closedWithLeftovers).tidy().mon().ranges()).isEmpty();
    }
}
