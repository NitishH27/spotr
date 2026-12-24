package com.spotr.auth;

import java.time.Duration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.spotr.auth.AuthDtos.AuthResponse;
import com.spotr.auth.AuthDtos.Session;
import com.spotr.auth.AuthDtos.SigninRequest;
import com.spotr.auth.AuthDtos.SignupRequest;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth/staff")
public class StaffAuthController {

    public static final String COOKIE = "spotr_rt";

    private final StaffAuthService auth;
    private final RefreshTokenService refreshTokens;

    public StaffAuthController(StaffAuthService auth, RefreshTokenService refreshTokens) {
        this.auth = auth;
        this.refreshTokens = refreshTokens;
    }

    @PostMapping("/signup")
    ResponseEntity<AuthResponse> signup(@Valid @RequestBody SignupRequest req) {
        return withCookie(HttpStatus.CREATED, auth.signup(req));
    }

    @PostMapping("/signin")
    ResponseEntity<AuthResponse> signin(@Valid @RequestBody SigninRequest req) {
        return withCookie(HttpStatus.OK, auth.signin(req));
    }

    @PostMapping("/refresh")
    ResponseEntity<AuthResponse> refresh(@CookieValue(name = COOKIE, required = false) String token) {
        return withCookie(HttpStatus.OK, auth.refresh(token));
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@CookieValue(name = COOKIE, required = false) String token) {
        auth.logout(token);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).build();
    }

    private ResponseEntity<AuthResponse> withCookie(HttpStatus status, Session session) {
        return ResponseEntity.status(status)
            .header(HttpHeaders.SET_COOKIE, cookie(session.refreshToken(), refreshTokens.ttl()))
            .body(session.body());
    }

    // HttpOnly: page scripts can't read it. SameSite=Strict: other sites can't make the browser send it.
    // Secure: browsers treat localhost as secure, so this works in dev too (build plan D4).
    private static String cookie(String value, Duration maxAge) {
        return ResponseCookie.from(COOKIE, value)
            .httpOnly(true).secure(true).sameSite("Strict").path("/api/auth").maxAge(maxAge)
            .build().toString();
    }
}
