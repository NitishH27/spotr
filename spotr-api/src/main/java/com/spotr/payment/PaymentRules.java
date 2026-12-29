package com.spotr.payment;

import java.time.LocalDate;

import com.spotr.common.ApiException;
import com.spotr.common.Money;

/** The checks every payment passes, wherever it's recorded (PRD-003 §5.3). Pure functions, unit-tested. */
public final class PaymentRules {

    private PaymentRules() {
    }

    /** Throws a 400 under the right field if the payment can't be taken against {@code balanceMinor}. */
    public static void check(long amountMinor, LocalDate paidOn, long balanceMinor, LocalDate today) {
        if (balanceMinor <= 0) {
            throw ApiException.badRequest("amountMinor", "nothing is left to pay on this plan");
        }
        if (amountMinor > balanceMinor) {
            // no advance credit (PRD-003 Q4)
            throw ApiException.badRequest("amountMinor", "that's more than what's left (" + Money.rupees(balanceMinor) + ")");
        }
        if (paidOn.isAfter(today)) {
            throw ApiException.badRequest("paidOn", "the payment date can't be in the future");
        }
    }

    /** Joining fee and discount on a new membership (PRD-003 Q5, Q6). Throws 400 if the discount is too big. */
    public static void checkAdjustments(long priceMinor, long joiningFeeMinor, long discountMinor) {
        if (discountMinor > priceMinor + joiningFeeMinor) {
            throw ApiException.badRequest("discountMinor",
                "the discount can't be more than " + Money.rupees(priceMinor + joiningFeeMinor));
        }
    }
}
