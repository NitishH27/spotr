package com.spotr.member;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import com.spotr.member.MemberDtos.MemberDetail;
import com.spotr.member.MemberDtos.MemberPage;
import com.spotr.member.MemberDtos.MemberRequest;
import com.spotr.member.MemberDtos.MemberSummary;
import com.spotr.member.MemberDtos.MembershipRequest;

import jakarta.validation.Valid;

/** /api/app/members: owner only (grill Q18); the gym always comes from the token. */
@RestController
@RequestMapping("/api/app/members")
public class MemberController {

    private final MemberService memberService;

    public MemberController(MemberService memberService) {
        this.memberService = memberService;
    }

    @GetMapping
    MemberPage list(@AuthenticationPrincipal Jwt jwt,
                    @RequestParam(defaultValue = "") String q,
                    @RequestParam(defaultValue = "") String status,
                    @RequestParam(defaultValue = "name") String sort,
                    @RequestParam(defaultValue = "0") int page) {
        return memberService.list(staffGym(jwt), q, status, sort, page);
    }

    @GetMapping("/summary")
    MemberSummary summary(@AuthenticationPrincipal Jwt jwt) {
        return memberService.summary(staffGym(jwt));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    MemberDetail create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody MemberRequest req) {
        return memberService.create(gym(jwt), JwtService.staffId(jwt), req);
    }

    @GetMapping("/{id}")
    MemberDetail get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return memberService.get(staffGym(jwt), id);
    }

    @PutMapping("/{id}")
    MemberDetail update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody MemberRequest req) {
        return memberService.update(gym(jwt), id, req);
    }

    @PostMapping("/{id}/archive")
    MemberDetail archive(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return memberService.setArchived(gym(jwt), id, true);
    }

    @PostMapping("/{id}/restore")
    MemberDetail restore(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return memberService.setArchived(gym(jwt), id, false);
    }

    @PostMapping("/{id}/memberships")
    @ResponseStatus(HttpStatus.CREATED)
    MemberDetail startPlan(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody MembershipRequest req) {
        return memberService.startPlan(gym(jwt), JwtService.staffId(jwt), id, req);
    }

    @DeleteMapping("/{id}/memberships/{membershipId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeMembership(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable UUID membershipId) {
        memberService.removeMembership(gym(jwt), id, membershipId);
    }

    /** Any staff member of the gym (owner or trainer, PRD-006 Q6): read-only lookups. */
    private static UUID staffGym(Jwt jwt) {
        return JwtService.requireGymId(jwt);
    }

    private static UUID gym(Jwt jwt) {
        JwtService.requireOwner(jwt);
        return JwtService.requireGymId(jwt);
    }
}
