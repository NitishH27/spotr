package com.spotr.common;

/** Indian mobile numbers: 10 digits starting 6–9, stored as E.164 ("+919876543210"). */
public final class PhoneNumbers {

    private PhoneNumbers() {
    }

    /** True if {@code raw} is an Indian mobile, allowing spaces, dashes and an optional +91 / 91 prefix. */
    public static boolean isValid(String raw) {
        return tenDigits(raw) != null;
    }

    /** Returns the E.164 form, e.g. "98765 43210" → "+919876543210". Throws if not valid. */
    public static String normalize(String raw) {
        String digits = tenDigits(raw);
        if (digits == null) {
            throw new IllegalArgumentException("not an Indian mobile number");
        }
        return "+91" + digits;
    }

    /**
     * For logs: "+919876543210" → "+91*****43210". Phone numbers never appear in full in logs (ARCHITECTURE.md §4).
     * Plain asterisks, because the Windows console printed the first version's "•" dots as "?" (PRD-004 Q15).
     */
    public static String mask(String e164) {
        if (e164 == null || e164.length() < 8) {
            return "***";
        }
        return e164.substring(0, 3) + "*****" + e164.substring(e164.length() - 5);
    }

    private static String tenDigits(String raw) {
        if (raw == null || !raw.matches("[+0-9\\s-]+")) {
            return null;
        }
        String digits = raw.replaceAll("\\D", "");
        if (digits.length() == 12 && digits.startsWith("91")) {
            digits = digits.substring(2);
        }
        return digits.matches("[6-9]\\d{9}") ? digits : null;
    }
}
