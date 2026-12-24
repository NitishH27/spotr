package com.spotr.gym;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * A gym's weekly timings: per weekday, open or closed, with one or two time ranges (grill Q5).
 * Times are "HH:mm" in the gym's timezone (Asia/Kolkata). Ranges stay within one day (build plan D5).
 * Stored in gyms.opening_hours as JSON.
 */
public record OpeningHours(
    @NotNull @Valid Day mon, @NotNull @Valid Day tue, @NotNull @Valid Day wed, @NotNull @Valid Day thu,
    @NotNull @Valid Day fri, @NotNull @Valid Day sat, @NotNull @Valid Day sun) {

    public record Day(boolean open, List<@Valid TimeRange> ranges) {
        public Day {
            ranges = ranges == null ? List.of() : List.copyOf(ranges);
        }
    }

    public record TimeRange(
        @NotNull @Pattern(regexp = "([01]\\d|2[0-3]):[0-5]\\d", message = "use a time like 05:30") String from,
        @NotNull @Pattern(regexp = "([01]\\d|2[0-3]):[0-5]\\d", message = "use a time like 05:30") String to) {
    }

    /** Checks the rules annotations can't express. Returns a message to show, or null if all good. */
    public String problem() {
        for (Map.Entry<String, Day> entry : days().entrySet()) {
            String name = entry.getKey();
            Day day = entry.getValue();
            if (!day.open()) {
                continue;
            }
            if (day.ranges().isEmpty()) {
                return "add opening times for " + name;
            }
            if (day.ranges().size() > 2) {
                return "use at most two time ranges on " + name;
            }
            List<TimeRange> sorted = new ArrayList<>(day.ranges());
            sorted.sort(Comparator.comparing(TimeRange::from));
            for (int i = 0; i < sorted.size(); i++) {
                TimeRange r = sorted.get(i);
                // "HH:mm" strings sort the same way as the times they spell.
                if (r.from().compareTo(r.to()) >= 0) {
                    return "on " + name + ", closing time must be after opening time";
                }
                if (i > 0 && sorted.get(i - 1).to().compareTo(r.from()) > 0) {
                    return "the times on " + name + " overlap";
                }
            }
        }
        return null;
    }

    /** Closed days keep no ranges, so the stored JSON stays tidy. */
    public OpeningHours tidy() {
        return new OpeningHours(t(mon), t(tue), t(wed), t(thu), t(fri), t(sat), t(sun));
    }

    private static Day t(Day d) {
        return d.open() ? d : new Day(false, List.of());
    }

    private Map<String, Day> days() {
        Map<String, Day> days = new LinkedHashMap<>();
        days.put("monday", mon);
        days.put("tuesday", tue);
        days.put("wednesday", wed);
        days.put("thursday", thu);
        days.put("friday", fri);
        days.put("saturday", sat);
        days.put("sunday", sun);
        return days;
    }
}
