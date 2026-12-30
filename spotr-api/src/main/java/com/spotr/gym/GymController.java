package com.spotr.gym;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.spotr.auth.JwtService;
import com.spotr.gym.GymDtos.GymDto;
import com.spotr.gym.GymDtos.GymRequest;
import com.spotr.gym.GymDtos.SlugAvailability;
import com.spotr.common.Colours;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/app/gym")
public class GymController {

    private final GymService gymService;

    public GymController(GymService gymService) {
        this.gymService = gymService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    GymDto create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody GymRequest req) {
        JwtService.requireOwner(jwt);
        return gymService.create(JwtService.staffId(jwt), req);
    }

    @PutMapping
    GymDto update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody GymRequest req) {
        JwtService.requireOwner(jwt);
        return gymService.update(JwtService.requireGymId(jwt), req);
    }

    /** The gym's brand colours for everyone at the gym and the public page (PRD-010). Owner only. */
    @PutMapping("/colours")
    GymDto colours(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Colours colours) {
        JwtService.requireOwner(jwt);
        return gymService.setColours(JwtService.requireGymId(jwt), colours);
    }

    /** A new check-in code for the QR poster (PRD-005 §5.1). Old posters stop working. */
    @PostMapping("/checkin-code")
    java.util.Map<String, String> regenerateCheckinCode(@AuthenticationPrincipal Jwt jwt) {
        JwtService.requireOwner(jwt);
        return java.util.Map.of("code", gymService.regenerateCheckinCode(JwtService.requireGymId(jwt)));
    }

    @GetMapping("/slug-available")
    SlugAvailability slugAvailable(@RequestParam String slug) {
        return new SlugAvailability(gymService.slugAvailable(slug));
    }
}
