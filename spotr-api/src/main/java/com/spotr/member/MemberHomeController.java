package com.spotr.member;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.spotr.auth.JwtService;
import com.spotr.common.Colours;
import com.spotr.member.MemberDtos.MemberHome;

/** /api/me: the signed-in member's own page. Needs a member token (SecurityConfig); member and gym come from it. */
@RestController
public class MemberHomeController {

    private final MemberService memberService;

    public MemberHomeController(MemberService memberService) {
        this.memberService = memberService;
    }

    @GetMapping("/api/me")
    MemberHome home(@AuthenticationPrincipal Jwt jwt) {
        return memberService.home(JwtService.requireGymId(jwt), JwtService.memberId(jwt));
    }

    /** The member's own colours (PRD-010). Only for themselves; {@code Colours.NONE} = use the gym's. */
    @PutMapping("/api/me/colours")
    Colours setColours(@AuthenticationPrincipal Jwt jwt, @jakarta.validation.Valid @RequestBody Colours colours) {
        return memberService.setColours(JwtService.requireGymId(jwt), JwtService.memberId(jwt), colours);
    }
}
