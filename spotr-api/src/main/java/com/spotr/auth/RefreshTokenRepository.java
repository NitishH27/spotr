package com.spotr.auth;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /**
     * Revokes the token only if it is still usable. Returns 1 if this call revoked it, 0 otherwise.
     * Doing check-and-revoke in one statement means two requests can't both use the same token.
     */
    @Modifying
    @Query("""
        update RefreshToken t set t.revokedAt = :now
        where t.tokenHash = :hash and t.revokedAt is null and t.expiresAt > :now
        """)
    int revokeIfActive(@Param("hash") String tokenHash, @Param("now") Instant now);
}
