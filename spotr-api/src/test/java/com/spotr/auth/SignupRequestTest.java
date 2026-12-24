package com.spotr.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import com.spotr.auth.AuthDtos.SignupRequest;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

class SignupRequestTest {

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();

    @AfterAll
    static void close() {
        FACTORY.close();
    }

    private static Set<String> badFields(SignupRequest req) {
        return FACTORY.getValidator().validate(req).stream()
            .map(v -> v.getPropertyPath().toString()).collect(Collectors.toSet());
    }

    private static SignupRequest withPassword(String password) {
        return new SignupRequest("Asha", "asha@example.com", "9876543210", password);
    }

    @Test
    void passwordMustBe8To72Characters() {
        assertThat(badFields(withPassword("a".repeat(7)))).containsExactly("password");
        assertThat(badFields(withPassword("a".repeat(8)))).isEmpty();
        assertThat(badFields(withPassword("a".repeat(72)))).isEmpty();
        assertThat(badFields(withPassword("a".repeat(73)))).containsExactly("password");
    }

    @Test
    void tidiesNameAndEmail() {
        SignupRequest req = new SignupRequest("  Asha  ", "  Asha@Example.COM ", "9876543210", "password1");
        assertThat(req.name()).isEqualTo("Asha");
        assertThat(req.email()).isEqualTo("asha@example.com");
    }

    @Test
    void rejectsBadEmailPhoneAndBlankName() {
        assertThat(badFields(new SignupRequest(" ", "not-an-email", "12345", "password1")))
            .containsExactlyInAnyOrder("name", "email", "phone");
    }
}
