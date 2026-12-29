package com.spotr.lead;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.spotr.auth.JwtService;
import com.spotr.lead.LeadDtos.LeadDto;
import com.spotr.lead.LeadDtos.LeadSummary;
import com.spotr.lead.LeadDtos.PublicGym;
import com.spotr.lead.LeadDtos.StatusRequest;
import com.spotr.lead.LeadDtos.TrialRequest;

import jakarta.validation.Valid;

/** The public gym page + trial form (no sign-in), and the owner's trial requests (PRD-007). */
@RestController
public class LeadController {

    private final LeadService leads;

    public LeadController(LeadService leads) {
        this.leads = leads;
    }

    @GetMapping("/api/public/gyms/{slug}")
    PublicGym publicPage(@PathVariable String slug) {
        return leads.publicPage(slug);
    }

    @PostMapping("/api/public/gyms/{slug}/trials")
    @ResponseStatus(HttpStatus.CREATED)
    void requestTrial(@PathVariable String slug, @Valid @RequestBody TrialRequest req, jakarta.servlet.http.HttpServletRequest http) {
        leads.requestTrial(slug, req, http.getRemoteAddr());
    }

    @GetMapping("/api/app/leads")
    List<LeadDto> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "OPEN") String status) {
        return leads.list(ownerGym(jwt), status);
    }

    @GetMapping("/api/app/leads/summary")
    LeadSummary summary(@AuthenticationPrincipal Jwt jwt) {
        return leads.summary(ownerGym(jwt));
    }

    @PutMapping("/api/app/leads/{id}/status")
    LeadDto setStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody StatusRequest req) {
        return leads.setStatus(ownerGym(jwt), id, req.status());
    }

    /** Leads are owner-only (Q11). */
    private static UUID ownerGym(Jwt jwt) {
        JwtService.requireOwner(jwt);
        return JwtService.requireGymId(jwt);
    }
}
