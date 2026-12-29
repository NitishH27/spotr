package com.spotr.memberauth;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface MemberOtpRepository extends JpaRepository<MemberOtp, UUID> {

    // SELECT TOP 1 * FROM member_otps WHERE phone = ? AND request_ip = ? ORDER BY created_at DESC
    // (the 30-second gap is per number *and* IP, so someone else asking for your number doesn't make you wait)
    Optional<MemberOtp> findFirstByPhoneAndRequestIpOrderByCreatedAtDesc(String phone, String requestIp);

    // SELECT COUNT(*) FROM member_otps WHERE phone = ? AND request_ip = ? AND created_at > ?   (5 an hour, yours)
    long countByPhoneAndRequestIpAndCreatedAtAfter(String phone, String requestIp, Instant since);

    // SELECT COUNT(*) FROM member_otps WHERE phone = ? AND created_at > ?   (15 an hour for a number, SMS cost cap)
    long countByPhoneAndCreatedAtAfter(String phone, Instant since);

    // SELECT COUNT(*) FROM member_otps WHERE request_ip = ? AND created_at > ?   (20 an hour from one IP)
    long countByRequestIpAndCreatedAtAfter(String requestIp, Instant since);

    // SELECT * FROM member_otps WHERE phone = ? AND consumed_at IS NULL AND expires_at > ? AND attempts < ?
    // ORDER BY created_at DESC   (every code that can still be tried: a newer one asked by someone else doesn't cancel yours)
    List<MemberOtp> findAllByPhoneAndConsumedAtIsNullAndExpiresAtAfterAndAttemptsLessThanOrderByCreatedAtDesc(
        String phone, Instant now, int maxAttempts);

    /**
     * A wrong code uses up one try on every open code of the number, in one statement:
     * UPDATE member_otps SET attempts = attempts + 1 WHERE phone = ? AND consumed_at IS NULL AND expires_at > ? AND attempts < ?.
     * So 5 wrong guesses still end every open code, however many there are.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE MemberOtp o SET o.attempts = o.attempts + 1 WHERE o.phone = :phone AND o.consumedAt IS NULL AND o.expiresAt > :now AND o.attempts < :max")
    int useOneTryOnOpenCodes(@Param("phone") String phone, @Param("now") Instant now, @Param("max") int max);

    /**
     * Uses up one try, in a single statement: UPDATE member_otps SET attempts = attempts + 1 WHERE id = ? AND attempts < ?.
     * The database does the read and the write together, so parallel guesses can't all see the same count.
     * Returns 0 when no tries are left.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE MemberOtp o SET o.attempts = o.attempts + 1 WHERE o.id = :id AND o.attempts < :max")
    int useOneTry(@Param("id") UUID id, @Param("max") int max);
}
