package com.spotr.memberauth;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.spotr.auth.JwtService;
import com.spotr.auth.RefreshTokenService;
import com.spotr.common.ApiException;
import com.spotr.common.PhoneNumbers;
import com.spotr.member.Member;
import com.spotr.member.MemberDtos.SignInChoice;
import com.spotr.member.MemberService;
import com.spotr.memberauth.MemberAuthDtos.GymChoices;
import com.spotr.memberauth.MemberAuthDtos.Issued;
import com.spotr.memberauth.MemberAuthDtos.MemberSession;
import com.spotr.memberauth.MemberAuthDtos.SignedInMember;

/** Member sign-in with a one-time code (PRD-004 §5.1–5.5). */
@Service
public class MemberAuthService {

    static final Duration CODE_TTL = Duration.ofMinutes(5);
    static final Duration RESEND_GAP = Duration.ofSeconds(30);
    static final int MAX_PER_HOUR = 5;            // per number per IP: what one person can ask for
    static final int MAX_PER_NUMBER_HOUR = 15;    // per number, all IPs: SMS cost cap
    static final int MAX_PER_IP_HOUR = 20;        // per IP, all numbers: one machine spraying numbers
    static final String WRONG_CODE = "that code is wrong or expired";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final MemberOtpRepository otps;
    private final MemberRefreshTokenRepository tokens;
    private final MemberService memberService;
    private final JwtService jwtService;
    private final SmsSender sms;
    private final SecretKey key;
    private final Clock clock;
    private final Duration refreshTtl;

    public MemberAuthService(MemberOtpRepository otps, MemberRefreshTokenRepository tokens, MemberService memberService,
                             JwtService jwtService, SmsSender sms, SecretKey jwtKey, Clock clock,
                             @Value("${spotr.auth.refresh-ttl}") Duration refreshTtl) {
        this.otps = otps;
        this.tokens = tokens;
        this.memberService = memberService;
        this.jwtService = jwtService;
        this.sms = sms;
        this.key = jwtKey;
        this.clock = clock;
        this.refreshTtl = refreshTtl;
    }

    public Duration refreshTtl() {
        return refreshTtl;
    }

    /**
     * Makes a code for the number. Same answer for every number (Q3): a row is stored either way so the limits
     * behave identically, but the SMS only goes out if the number belongs to a member.
     */
    @Transactional
    public void requestCode(String rawPhone, String ip) {
        String phone = PhoneNumbers.normalize(rawPhone);
        Instant now = clock.instant();
        Instant hourAgo = now.minus(Duration.ofHours(1));
        otps.findFirstByPhoneAndRequestIpOrderByCreatedAtDesc(phone, ip)
            .filter(last -> last.getCreatedAt().isAfter(now.minus(RESEND_GAP)))
            .ifPresent(last -> {
                long wait = Duration.between(now, last.getCreatedAt().plus(RESEND_GAP)).toSeconds() + 1;
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, null, "wait " + wait + " seconds before asking again");
            });
        if (otps.countByPhoneAndRequestIpAndCreatedAtAfter(phone, ip, hourAgo) >= MAX_PER_HOUR
            || otps.countByPhoneAndCreatedAtAfter(phone, hourAgo) >= MAX_PER_NUMBER_HOUR) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, null, "too many codes for this number. try again in an hour");
        }
        if (otps.countByRequestIpAndCreatedAtAfter(ip, hourAgo) >= MAX_PER_IP_HOUR) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, null, "too many codes asked from this network. try again in an hour");
        }
        String code = "%06d".formatted(RANDOM.nextInt(1_000_000));
        otps.save(new MemberOtp(phone, hmac(phone, code), now, now.plus(CODE_TTL), ip));
        if (!memberService.signInChoices(phone).isEmpty()) {
            sms.send(phone, code + " is your spotr code. it expires in 5 minutes.");
        }
    }

    /**
     * Checks the code. Returns a session, or the gym choices when the number is at several gyms (code kept).
     * {@code noRollbackFor}: a wrong code throws a 401, but the extra failed attempt must still be saved, otherwise
     * someone could guess forever. Normally an exception undoes all database changes of the method.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public Object verify(String rawPhone, String code, UUID memberId) {
        String phone = PhoneNumbers.normalize(rawPhone);
        Instant now = clock.instant();
        // any open code of the number may match: a newer code someone else asked for doesn't cancel yours
        byte[] given = hmac(phone, code).getBytes(StandardCharsets.UTF_8);
        MemberOtp match = otps.findAllByPhoneAndConsumedAtIsNullAndExpiresAtAfterAndAttemptsLessThanOrderByCreatedAtDesc(
                phone, now, MemberOtp.MAX_ATTEMPTS).stream()
            .filter(o -> MessageDigest.isEqual(o.getCodeHash().getBytes(StandardCharsets.UTF_8), given))
            .findFirst().orElse(null);
        if (match == null) {
            otps.useOneTryOnOpenCodes(phone, now, MemberOtp.MAX_ATTEMPTS);   // atomic, so parallel guesses all count
            throw ApiException.unauthorized(WRONG_CODE);
        }
        // the right code counts as a try too, atomically: if a burst of wrong guesses just used the last one, refuse
        if (otps.useOneTry(match.getId(), MemberOtp.MAX_ATTEMPTS) == 0) {
            throw ApiException.unauthorized(WRONG_CODE);
        }
        MemberOtp otp = otps.findById(match.getId()).orElseThrow();   // reload: the UPDATE cleared the persistence context
        List<SignInChoice> choices = memberService.signInChoices(phone);
        if (choices.isEmpty()) {
            throw ApiException.unauthorized("this number isn't registered with a gym yet. ask at your gym's desk.");
        }
        SignInChoice chosen = choices.size() == 1 ? choices.get(0)
            : choices.stream().filter(c -> c.memberId().equals(memberId)).findFirst().orElse(null);
        if (chosen == null) {
            return new GymChoices(choices.stream().map(c -> new GymChoices.Choice(c.memberId(), c.gymName())).toList());
        }
        otp.consume(now);
        return issue(chosen.memberId(), chosen.gymId(), chosen.memberName(), chosen.gymName());
    }

    /** Swaps a member refresh cookie for new tokens (rotation). Archived members are refused. */
    @Transactional
    public Issued refresh(String raw) {
        if (raw == null || raw.isBlank()) {
            throw ApiException.unauthorized("please sign in again");
        }
        String hash = RefreshTokenService.hash(raw);
        if (tokens.revokeIfActive(hash, clock.instant()) != 1) {
            throw ApiException.unauthorized("please sign in again");
        }
        UUID memberId = tokens.findByTokenHash(hash).orElseThrow().getMemberId();
        Member m = memberService.activeMember(memberId).orElseThrow(() -> ApiException.unauthorized("please sign in again"));
        String gymName = memberService.signInChoices(m.getPhone()).stream()
            .filter(c -> c.memberId().equals(memberId)).map(SignInChoice::gymName).findFirst().orElse("");
        return issue(m.getId(), m.getGymId(), m.getName(), gymName);
    }

    @Transactional
    public void logout(String raw) {
        if (raw != null && !raw.isBlank()) {
            tokens.revokeIfActive(RefreshTokenService.hash(raw), clock.instant());
        }
    }

    Issued issue(UUID memberId, UUID gymId, String name, String gymName) {
        String raw = RefreshTokenService.newRawToken();
        tokens.save(new MemberRefreshToken(memberId, RefreshTokenService.hash(raw), clock.instant().plus(refreshTtl)));
        return new Issued(new MemberSession(jwtService.issueMember(memberId, gymId), new SignedInMember(memberId, name, gymName)), raw);
    }

    /** HMAC-SHA256 of "phone:code" with the server secret (Q5), as 64 hex characters. */
    String hmac(String phone, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal((phone + ":" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException(e);
        }
    }
}
