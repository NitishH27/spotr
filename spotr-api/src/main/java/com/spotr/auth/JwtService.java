package com.spotr.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.spotr.staff.Staff;

/**
 * Issues the short-lived access token (JWT) and reads our claims back out of a checked token.
 * Claims: sub = staff id, role, scope = "staff", gymId once the gym exists (build plan D3).
 */
@Service
public class JwtService {

    static final String GYM_ID = "gymId";

    private final JwtEncoder encoder;
    private final Duration accessTtl;

    public JwtService(JwtEncoder encoder, @Value("${spotr.auth.access-ttl}") Duration accessTtl) {
        this.encoder = encoder;
        this.accessTtl = accessTtl;
    }

    public String issue(Staff staff) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
            .subject(staff.getId().toString())
            .issuedAt(now)
            .expiresAt(now.plus(accessTtl))
            .claim("scope", "staff")
            .claim("role", staff.getRole().name());
        if (staff.getGymId() != null) {
            claims.claim(GYM_ID, staff.getGymId().toString());
        }
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }

    public static UUID staffId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    /** The caller's gym, or null if they haven't set it up yet (or their token predates setup). */
    public static UUID gymId(Jwt jwt) {
        String gymId = jwt.getClaimAsString(GYM_ID);
        return gymId == null ? null : UUID.fromString(gymId);
    }

    public static String role(Jwt jwt) {
        return jwt.getClaimAsString("role");
    }
}
