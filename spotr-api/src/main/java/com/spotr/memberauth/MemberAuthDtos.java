package com.spotr.memberauth;

import java.util.List;
import java.util.UUID;

import com.spotr.common.IndianMobile;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public final class MemberAuthDtos {

    private MemberAuthDtos() {
    }

    public record CodeRequest(@NotBlank(message = "enter your mobile number") @IndianMobile String phone) {
    }

    public record VerifyRequest(
        @NotBlank(message = "enter your mobile number") @IndianMobile String phone,
        @NotBlank(message = "enter the code") @Pattern(regexp = "\\d{6}", message = "the code has 6 digits") String code,
        UUID memberId) {
    }

    public record CodeSent(String message) {
    }

    public record SignedInMember(UUID id, String name, String gymName) {
    }

    /** Signed in: token + who. */
    public record MemberSession(String accessToken, SignedInMember member) {
    }

    /** The number belongs to several gyms: pick one and verify again with its memberId (code not used up). */
    public record GymChoices(List<Choice> choices) {
        public record Choice(UUID memberId, String gymName) {
        }
    }

    /** Session plus the new refresh token, from the service to the controller (which puts it in the cookie). */
    record Issued(MemberSession body, String refreshToken) {
    }
}
