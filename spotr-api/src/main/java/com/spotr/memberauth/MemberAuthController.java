package com.spotr.memberauth;

import java.time.Duration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.spotr.memberauth.MemberAuthDtos.CodeRequest;
import com.spotr.memberauth.MemberAuthDtos.CodeSent;
import com.spotr.memberauth.MemberAuthDtos.Issued;
import com.spotr.memberauth.MemberAuthDtos.MemberSession;
import com.spotr.memberauth.MemberAuthDtos.VerifyRequest;

import jakarta.validation.Valid;

/** /api/auth/member: open to everyone (you can't be signed in before signing in). */
@RestController
@RequestMapping("/api/auth/member")
public class MemberAuthController {

    public static final String COOKIE = "spotr_mrt";

    private final MemberAuthService auth;

    public MemberAuthController(MemberAuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/otp")
    @ResponseStatus(HttpStatus.ACCEPTED)
    CodeSent requestCode(@Valid @RequestBody CodeRequest req, jakarta.servlet.http.HttpServletRequest http) {
        auth.requestCode(req.phone(), http.getRemoteAddr());
        return new CodeSent("if this number is registered with a gym, a code is on its way");
    }

    /** 200 with a session (+ cookie), or 200 with { choices } when the number is at several gyms. */
    @PostMapping("/verify")
    ResponseEntity<?> verify(@Valid @RequestBody VerifyRequest req) {
        Object result = auth.verify(req.phone(), req.code(), req.memberId());
        return result instanceof Issued issued ? withCookie(issued) : ResponseEntity.ok(result);
    }

    @PostMapping("/refresh")
    ResponseEntity<MemberSession> refresh(@CookieValue(name = COOKIE, required = false) String token) {
        return withCookie(auth.refresh(token));
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@CookieValue(name = COOKIE, required = false) String token) {
        auth.logout(token);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).build();
    }

    private ResponseEntity<MemberSession> withCookie(Issued issued) {
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie(issued.refreshToken(), auth.refreshTtl())).body(issued.body());
    }

    // Same flags as the staff cookie, different name and path, so both sessions can live in one browser (Q6).
    private static String cookie(String value, Duration maxAge) {
        return ResponseCookie.from(COOKIE, value)
            .httpOnly(true).secure(true).sameSite("Strict").path("/api/auth/member").maxAge(maxAge)
            .build().toString();
    }
}
