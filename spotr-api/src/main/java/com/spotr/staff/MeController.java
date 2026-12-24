package com.spotr.staff;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.spotr.auth.JwtService;
import com.spotr.common.ApiException;
import com.spotr.gym.GymDtos.GymDto;
import com.spotr.gym.GymService;

@RestController
public class MeController {

    public record MeResponse(StaffDto staff, GymDto gym) {
    }

    private final StaffRepository staffRepository;
    private final GymService gymService;

    public MeController(StaffRepository staffRepository, GymService gymService) {
        this.staffRepository = staffRepository;
        this.gymService = gymService;
    }

    /** Who is signed in, and their gym (null until setup). The dashboard loads this first. */
    @GetMapping("/api/app/me")
    MeResponse me(@AuthenticationPrincipal Jwt jwt) {
        Staff staff = staffRepository.findById(JwtService.staffId(jwt))
            .orElseThrow(() -> ApiException.unauthorized("please sign in again"));
        // Read the gym from the staff row, so /me is right even before the token is refreshed after setup.
        return new MeResponse(StaffDto.from(staff), gymService.find(staff.getGymId()).orElse(null));
    }
}
