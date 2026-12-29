package com.spotr.memberauth;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface MemberRefreshTokenRepository extends JpaRepository<MemberRefreshToken, UUID> {

    Optional<MemberRefreshToken> findByTokenHash(String tokenHash);

    /** Same one-statement "check and use up" as the staff version, so one token can't be used twice. */
    @Modifying
    @Query("""
        update MemberRefreshToken t set t.revokedAt = :now
        where t.tokenHash = :hash and t.revokedAt is null and t.expiresAt > :now
        """)
    int revokeIfActive(@Param("hash") String tokenHash, @Param("now") Instant now);
}
