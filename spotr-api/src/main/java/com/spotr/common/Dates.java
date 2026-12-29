package com.spotr.common;

import java.time.LocalDate;

/** Dates in messages the way THEME.md §10 writes them: "14 feb" (lowercase month), matching the web's formatDate. */
public final class Dates {

    private static final String[] MONTHS = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};

    private Dates() {
    }

    public static String shortDate(LocalDate d) {
        return d.getDayOfMonth() + " " + MONTHS[d.getMonthValue() - 1];
    }
}
