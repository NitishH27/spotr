package com.spotr.trainer;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.spotr.auth.JwtService;
import com.spotr.gym.OpeningHours;
import com.spotr.trainer.TrainerDtos.InviteCreated;
import com.spotr.trainer.TrainerDtos.InviteInfo;
import com.spotr.trainer.TrainerDtos.InviteRequest;
import com.spotr.trainer.TrainerDtos.TrainerDto;
import com.spotr.trainer.TrainerDtos.TrainersPage;

import jakarta.validation.Valid;

/** Trainer management (owner), a trainer's own shifts, and the public invite lookup. */
@RestController
public class TrainerController {

    private final TrainerService trainers;

    public TrainerController(TrainerService trainers) {
        this.trainers = trainers;
    }

    @GetMapping("/api/app/trainers")
    TrainersPage list(@AuthenticationPrincipal Jwt jwt) {
        return trainers.list(ownerGym(jwt));
    }

    @PostMapping("/api/app/trainers/invites")
    @ResponseStatus(HttpStatus.CREATED)
    InviteCreated invite(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody InviteRequest req) {
        return trainers.invite(ownerGym(jwt), JwtService.staffId(jwt), req.name(), req.phone());
    }

    @PostMapping("/api/app/trainers/{id}/deactivate")
    TrainerDto deactivate(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return trainers.setActive(ownerGym(jwt), id, false);
    }

    @PostMapping("/api/app/trainers/{id}/activate")
    TrainerDto activate(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return trainers.setActive(ownerGym(jwt), id, true);
    }

    @PutMapping("/api/app/trainers/{id}/shifts")
    TrainerDto shifts(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody OpeningHours shifts) {
        return trainers.setShifts(ownerGym(jwt), id, shifts);
    }

    /** A trainer's own record (shifts) for their "more" page. */
    @GetMapping("/api/app/trainers/me")
    TrainerDto me(@AuthenticationPrincipal Jwt jwt) {
        return trainers.me(JwtService.requireGymId(jwt), JwtService.staffId(jwt));
    }

    /** Public (no sign-in): what the /join page shows. 404 if the link is expired, used or wrong. */
    @GetMapping("/api/public/invites/{token}")
    InviteInfo inviteInfo(@PathVariable String token) {
        return trainers.inviteInfo(token);
    }

    private static UUID ownerGym(Jwt jwt) {
        JwtService.requireOwner(jwt);
        return JwtService.requireGymId(jwt);
    }
}
