package com.spotr.auth;

import java.util.Locale;

import com.spotr.common.IndianMobile;
import com.spotr.staff.StaffDto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request and response shapes for /api/auth/staff. Inputs are tidied (trimmed, lowercased) before validation runs. */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record SignupRequest(
        @NotBlank(message = "enter your name") @Size(max = 50, message = "50 characters at most") String name,
        @NotBlank(message = "enter your email") @Email(message = "enter a valid email") @Size(max = 254) String email,
        @NotBlank(message = "enter your mobile number") @IndianMobile String phone,
        @NotBlank(message = "enter a password") @Size(min = 8, max = 72, message = "use 8 to 72 characters") String password) {

        public SignupRequest {
            name = name == null ? null : name.strip();
            email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
        }
    }

    public record SigninRequest(
        @NotBlank(message = "enter your email") String email,
        @NotBlank(message = "enter your password") String password) {

        public SigninRequest {
            email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
        }
    }

    public record AuthResponse(String accessToken, StaffDto staff) {
    }

    /** What a successful sign-up/sign-in/refresh produces: the body, plus the refresh token for the cookie. */
    public record Session(AuthResponse body, String refreshToken) {
    }
}
