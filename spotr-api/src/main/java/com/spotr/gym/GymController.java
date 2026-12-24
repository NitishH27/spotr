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
import com.spotr.common.ApiException;
import com.spotr.gym.GymDtos.GymDto;
import com.spotr.gym.GymDtos.GymRequest;
import com.spotr.gym.GymDtos.SlugAvailability;
import com.spotr.staff.Staff;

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
        requireOwner(jwt);
        return gymService.create(JwtService.staffId(jwt), req);
    }

    @PutMapping
    GymDto update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody GymRequest req) {
        requireOwner(jwt);
        if (JwtService.gymId(jwt) == null) {
            throw ApiException.notFound("set up your gym first");
        }
        return gymService.update(JwtService.gymId(jwt), req);
    }

    @GetMapping("/slug-available")
    SlugAvailability slugAvailable(@RequestParam String slug) {
        return new SlugAvailability(gymService.slugAvailable(slug));
    }

    private static void requireOwner(Jwt jwt) {
        if (!Staff.Role.OWNER.name().equals(JwtService.role(jwt))) {
            throw new ApiException(HttpStatus.FORBIDDEN, null, "only the gym owner can do this");
        }
    }
}
