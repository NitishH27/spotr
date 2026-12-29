package com.spotr.pt;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.spotr.auth.JwtService;
import com.spotr.member.MemberDtos.MemberDetail;
import com.spotr.pt.PtDtos.MyClientRow;
import com.spotr.pt.PtDtos.SellRequest;
import com.spotr.staff.Staff;

import jakarta.validation.Valid;

@RestController
public class PtController {

    private final PtService pt;

    public PtController(PtService pt) {
        this.pt = pt;
    }

    /** Owner only: selling is a money action. */
    @PostMapping("/api/app/members/{memberId}/pt-packages")
    @ResponseStatus(HttpStatus.CREATED)
    MemberDetail sell(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID memberId, @Valid @RequestBody SellRequest req) {
        JwtService.requireOwner(jwt);
        return pt.sell(JwtService.requireGymId(jwt), JwtService.staffId(jwt), memberId, req);
    }

    /** Owner, or the package's trainer. */
    @PostMapping("/api/app/pt-packages/{packageId}/sessions")
    @ResponseStatus(HttpStatus.CREATED)
    MemberDetail logSession(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID packageId) {
        return pt.logSession(JwtService.requireGymId(jwt), JwtService.staffId(jwt), isOwner(jwt), packageId);
    }

    @DeleteMapping("/api/app/pt-sessions/{sessionId}")
    MemberDetail deleteSession(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID sessionId) {
        return pt.deleteSession(JwtService.requireGymId(jwt), JwtService.staffId(jwt), isOwner(jwt), sessionId);
    }

    /** A trainer's own PT clients (owners have none, so they get an empty list). */
    @GetMapping("/api/app/pt/mine")
    List<MyClientRow> mine(@AuthenticationPrincipal Jwt jwt) {
        return pt.mine(JwtService.requireGymId(jwt), JwtService.staffId(jwt));
    }

    private static boolean isOwner(Jwt jwt) {
        return Staff.Role.OWNER.name().equals(JwtService.role(jwt));
    }
}
