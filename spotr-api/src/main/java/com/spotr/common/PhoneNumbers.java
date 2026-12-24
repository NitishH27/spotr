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
