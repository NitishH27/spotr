package com.spotr.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.spotr.common.ApiException;
import com.spotr.common.Money;

class PaymentRulesTest {

    static final LocalDate TODAY = LocalDate.of(2027, 3, 10);

    @Test
    void acceptsUpToTheBalanceOnOrBeforeToday() {
        assertThatCode(() -> PaymentRules.check(50_000, TODAY, 50_000, TODAY)).doesNotThrowAnyException();
        assertThatCode(() -> PaymentRules.check(100, TODAY.minusYears(1), 50_000, TODAY)).doesNotThrowAnyException();
    }

    @Test
    void refusesOverpaymentFutureDatesAndPaidPlans() {
        assertThatThrownBy(() -> PaymentRules.check(50_001, TODAY, 50_000, TODAY))
            .isInstanceOf(ApiException.class).hasMessage("that's more than what's left (₹500)");
        assertThatThrownBy(() -> PaymentRules.check(100, TODAY.plusDays(1), 50_000, TODAY))
            .hasMessage("the payment date can't be in the future");
        assertThatThrownBy(() -> PaymentRules.check(100, TODAY, 0, TODAY))
            .hasMessage("nothing is left to pay on this plan");
    }

    @Test
    void discountCantExceedPricePlusFee() {
        assertThatCode(() -> PaymentRules.checkAdjustments(120_000, 50_000, 170_000)).doesNotThrowAnyException();
        assertThatThrownBy(() -> PaymentRules.checkAdjustments(120_000, 50_000, 170_001))
            .hasMessage("the discount can't be more than ₹1,700");
    }

    @Test
    void rupeesForMessages() {
        assertThat(Money.rupees(120_000)).isEqualTo("₹1,200");
        assertThat(Money.rupees(10_000_000)).isEqualTo("₹1,00,000");
        assertThat(Money.rupees(35_050)).isEqualTo("₹350.50");
        assertThat(Money.rupees(0)).isEqualTo("₹0");
        assertThat(Money.rupees(99_99_99_900L)).isEqualTo("₹99,99,999");
        assertThat(Money.rupees(1_23_45_67_801L)).isEqualTo("₹1,23,45,678.01");
    }
}
