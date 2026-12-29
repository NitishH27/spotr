package com.spotr.trainer;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.spotr.common.IndianMobile;
import com.spotr.gym.OpeningHours;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class TrainerDtos {

    private TrainerDtos() {
    }

    public record InviteRequest(
        @NotBlank(message = "enter the trainer's name") @Size(max = 50, message = "50 characters at most") String name,
        @NotBlank(message = "enter their mobile number") @IndianMobile String phone) {

        public InviteRequest {
            name = name == null ? null : name.strip();
        }
    }

    /** Returned once, right after inviting: the raw token goes into the link the owner shares. */
    public record InviteCreated(UUID id, String token, Instant expiresAt) {
    }

    public record PendingInvite(UUID id, String name, String phone, Instant expiresAt) {
    }

    /** What /join/<token> shows before the trainer types anything. */
    public record InviteInfo(String gymName, String name, String phone) {
    }

    public record AcceptRequest(
        @NotBlank String token,
        @NotBlank(message = "enter your email") @Email(message = "enter a valid email") @Size(max = 254) String email,
        @NotBlank(message = "enter a password") @Size(min = 8, max = 72, message = "use 8 to 72 characters") String password) {

        public AcceptRequest {
            email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
        }
    }

    /** One trainer; {@code shifts} null until the owner sets them. */
    public record TrainerDto(UUID id, String name, String phone, String email, boolean active, OpeningHours shifts) {
    }

    public record TrainersPage(List<TrainerDto> trainers, List<PendingInvite> invites) {
    }
}
