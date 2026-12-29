package com.spotr.plan;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.spotr.auth.JwtService;
import com.spotr.plan.PlanDtos.PlanDto;
import com.spotr.plan.PlanDtos.PlanRequest;

import jakarta.validation.Valid;

/** /api/app/plans: owner only; the gym always comes from the token. */
@RestController
@RequestMapping("/api/app/plans")
public class PlanController {

    private final PlanService planService;

    public PlanController(PlanService planService) {
        this.planService = planService;
    }

    @GetMapping
    List<PlanDto> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "false") boolean archived) {
        return planService.list(JwtService.requireGymId(jwt), archived);   // trainers may read plans (PRD-006 Q6)
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    PlanDto create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PlanRequest req) {
        return planService.create(gym(jwt), req);
    }

    @PutMapping("/{id}")
    PlanDto update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody PlanRequest req) {
        return planService.update(gym(jwt), id, req);
    }

    @PostMapping("/{id}/archive")
    PlanDto archive(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return planService.archive(gym(jwt), id);
    }

    @PostMapping("/{id}/restore")
    PlanDto restore(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return planService.restore(gym(jwt), id);
    }

    private static UUID gym(Jwt jwt) {
        JwtService.requireOwner(jwt);
        return JwtService.requireGymId(jwt);
    }
}
