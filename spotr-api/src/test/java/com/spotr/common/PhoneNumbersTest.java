package com.spotr.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PhoneNumbersTest {

    @Test
    void normalizesCommonInputsToE164() {
        assertThat(PhoneNumbers.normalize("9876543210")).isEqualTo("+919876543210");
        assertThat(PhoneNumbers.normalize("98765 43210")).isEqualTo("+919876543210");
        assertThat(PhoneNumbers.normalize("98765-43210")).isEqualTo("+919876543210");
        assertThat(PhoneNumbers.normalize("+91 98765 43210")).isEqualTo("+919876543210");
        assertThat(PhoneNumbers.normalize("919876543210")).isEqualTo("+919876543210");
    }

    @Test
    void rejectsNonMobileNumbers() {
        assertThat(PhoneNumbers.isValid("987654321")).isFalse();     // 9 digits
        assertThat(PhoneNumbers.isValid("98765432101")).isFalse();   // 11 digits
        assertThat(PhoneNumbers.isValid("5876543210")).isFalse();    // starts with 5
        assertThat(PhoneNumbers.isValid("98765abc10")).isFalse();
        assertThat(PhoneNumbers.isValid("")).isFalse();
        assertThat(PhoneNumbers.isValid(null)).isFalse();
        assertThatThrownBy(() -> PhoneNumbers.normalize("12345")).isInstanceOf(IllegalArgumentException.class);
    }
}
