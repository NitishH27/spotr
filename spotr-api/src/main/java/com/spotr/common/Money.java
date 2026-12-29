package com.spotr.common;

/** Paise → "₹1,200" / "₹1,00,000" / "₹350.50" for messages, matching the web app's lib/money.ts. */
public final class Money {

    private Money() {
    }

    public static String rupees(long minor) {
        long rupees = minor / 100;
        long paise = Math.abs(minor % 100);
        String sign = minor < 0 ? "-" : "";
        String whole = indianGrouping(Long.toString(Math.abs(rupees)));
        return "₹" + sign + whole + (paise == 0 ? "" : String.format(".%02d", paise));
    }

    /**
     * Indian digit grouping: the last 3 digits, then groups of 2 ("100000" → "1,00,000").
     * Java's NumberFormat only groups in equal sizes, so it can't do this.
     */
    static String indianGrouping(String digits) {
        if (digits.length() <= 3) {
            return digits;
        }
        String last3 = digits.substring(digits.length() - 3);
        String rest = digits.substring(0, digits.length() - 3);
        StringBuilder out = new StringBuilder();
        int firstGroup = rest.length() % 2 == 0 ? 2 : 1;
        out.append(rest, 0, firstGroup);
        for (int i = firstGroup; i < rest.length(); i += 2) {
            out.append(',').append(rest, i, i + 2);
        }
        return out + "," + last3;
    }
}
