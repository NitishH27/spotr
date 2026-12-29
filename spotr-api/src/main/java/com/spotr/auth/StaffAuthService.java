package com.spotr.auth;

import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.spotr.auth.AuthDtos.AuthResponse;
import com.spotr.auth.AuthDtos.Session;
import com.spotr.auth.AuthDtos.SigninRequest;
import com.spotr.auth.AuthDtos.SignupRequest;
import com.spotr.common.ApiException;
import com.spotr.common.PhoneNumbers;
import com.spotr.staff.Staff;
import com.spotr.staff.StaffDto;
import com.spotr.staff.StaffRepository;

/** Owner sign-up, sign-in, refresh and sign-out (PRD-001 §5.1–5.6). */
@Service
public class StaffAuthService {

    static final String WRONG_CREDENTIALS = "email or password is wrong";

    private final StaffRepository staffRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokens;

    public StaffAuthService(StaffRepository staffRepository, PasswordEncoder passwordEncoder,
                            JwtService jwtService, RefreshTokenService refreshTokens) {
        this.staffRepository = staffRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokens = refreshTokens;
    }

    @Transactional
    public Session signup(SignupRequest req) {
        // BCrypt only reads 72 bytes; an emoji is 4 bytes, so 72 characters can be more than that.
        if (req.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.badRequest("password", "that password is too long, try fewer special characters");
        }
        String phone = PhoneNumbers.normalize(req.phone());
        if (staffRepository.existsByEmail(req.email())) {
            throw ApiException.conflict("email", "an account with this email already exists");
        }
        if (staffRepository.existsByPhone(phone)) {
            throw ApiException.conflict("phone", "this number is already on another account");
        }
        Staff staff = staffRepository.save(new Staff(
            req.name(), req.email(), phone, passwordEncoder.encode(req.password()), Staff.Role.OWNER));
        return sessionFor(staff);
    }

    @Transactional
    public Session signin(SigninRequest req) {
        Staff staff = staffRepository.findByEmail(req.email())
            .filter(s -> passwordEncoder.matches(req.password(), s.getPasswordHash()))
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, null, WRONG_CREDENTIALS));
        requireActive(staff);
        return sessionFor(staff);
    }

    /** Swaps a refresh token for a new one plus a fresh access token (rotation). */
    @Transactional
    public Session refresh(String refreshToken) {
        Staff staff = staffRepository.findById(refreshTokens.consume(refreshToken))
            .orElseThrow(() -> ApiException.unauthorized("please sign in again"));
        requireActive(staff);
        return sessionFor(staff);
    }

    public void logout(String refreshToken) {
        refreshTokens.revoke(refreshToken);
    }

    /** Turned-off staff (PRD-006 Q4) can't sign in or refresh, so they're out within 15 minutes. */
    private static void requireActive(Staff staff) {
        if (!staff.isActive()) {
            throw ApiException.unauthorized("your account is turned off. ask the gym owner.");
        }
    }

    /** Starts a session for a staff member who just proved who they are (sign-up, sign-in, accepted invite). */
    public Session startSession(Staff staff) {
        return sessionFor(staff);
    }

    private Session sessionFor(Staff staff) {
        AuthResponse body = new AuthResponse(jwtService.issue(staff), StaffDto.from(staff));
        return new Session(body, refreshTokens.issue(staff.getId()));
    }
}
