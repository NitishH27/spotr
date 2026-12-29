package com.spotr.trainer;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.spotr.auth.RefreshTokenService;
import com.spotr.common.ApiException;
import com.spotr.common.PhoneNumbers;
import com.spotr.gym.GymDtos.GymDto;
import com.spotr.gym.GymService;
import com.spotr.gym.OpeningHours;
import com.spotr.staff.Staff;
import com.spotr.staff.StaffRepository;
import com.spotr.trainer.TrainerDtos.InviteCreated;
import com.spotr.trainer.TrainerDtos.InviteInfo;
import com.spotr.trainer.TrainerDtos.PendingInvite;
import com.spotr.trainer.TrainerDtos.TrainerDto;
import com.spotr.trainer.TrainerDtos.TrainersPage;

import tools.jackson.databind.ObjectMapper;

/** Trainers: invites, joining, turning off/on, shifts (PRD-006 §5.1–5.4). */
@Service
public class TrainerService {

    static final Duration INVITE_TTL = Duration.ofDays(7);
    static final String BAD_INVITE = "this invite link has expired or was already used";

    private final TrainerInviteRepository invites;
    private final StaffRepository staffRepository;
    private final GymService gymService;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper json;
    private final Clock clock;

    public TrainerService(TrainerInviteRepository invites, StaffRepository staffRepository, GymService gymService,
                          PasswordEncoder passwordEncoder, ObjectMapper json, Clock clock) {
        this.invites = invites;
        this.staffRepository = staffRepository;
        this.gymService = gymService;
        this.passwordEncoder = passwordEncoder;
        this.json = json;
        this.clock = clock;
    }

    /** The owner invites a trainer. The raw token is returned once, for the link; only its hash is stored. */
    @Transactional
    public InviteCreated invite(UUID gymId, UUID ownerId, String name, String rawPhone) {
        String phone = PhoneNumbers.normalize(rawPhone);
        if (staffRepository.existsByPhone(phone)) {
            throw ApiException.conflict("phone", "this number is already on a staff account");
        }
        String token = RefreshTokenService.newRawToken();
        Instant expires = clock.instant().plus(INVITE_TTL);
        TrainerInvite saved = invites.save(new TrainerInvite(gymId, name, phone, RefreshTokenService.hash(token), expires, ownerId));
        return new InviteCreated(saved.getId(), token, expires);
    }

    /** What the join page shows. Public: the unguessable token is the only key. */
    @Transactional(readOnly = true)
    public InviteInfo inviteInfo(String token) {
        TrainerInvite invite = usableInvite(token);
        String gymName = gymService.find(invite.getGymId()).map(GymDto::name).orElse("");
        return new InviteInfo(gymName, invite.getName(), invite.getPhone());
    }

    /** The trainer sets email + password: a TRAINER account in the inviting gym; the invite is used up. */
    @Transactional
    public Staff accept(String token, String email, String password) {
        TrainerInvite invite = usableInvite(token);
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.badRequest("password", "that password is too long, try fewer special characters");
        }
        if (staffRepository.existsByEmail(email)) {
            throw ApiException.conflict("email", "an account with this email already exists");
        }
        if (staffRepository.existsByPhone(invite.getPhone())) {
            throw ApiException.conflict(null, "this number is already on a staff account");
        }
        invite.accept(clock.instant());
        return staffRepository.save(Staff.trainer(invite.getName(), email, invite.getPhone(),
            passwordEncoder.encode(password), invite.getGymId()));
    }

    @Transactional(readOnly = true)
    public TrainersPage list(UUID gymId) {
        List<TrainerDto> trainers = staffRepository.findAllByGymIdAndRoleOrderByNameAsc(gymId, Staff.Role.TRAINER)
            .stream().map(this::toDto).toList();
        List<PendingInvite> pending = invites
            .findAllByGymIdAndAcceptedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(gymId, clock.instant()).stream()
            .map(i -> new PendingInvite(i.getId(), i.getName(), i.getPhone(), i.getExpiresAt())).toList();
        return new TrainersPage(trainers, pending);
    }

    /** Turn a trainer off/on (Q4). Owners can't be turned off: there\u0027d be nobody left to turn them on. */
    @Transactional
    public TrainerDto setActive(UUID gymId, UUID trainerId, boolean active) {
        Staff trainer = trainer(gymId, trainerId);
        trainer.setActive(active);
        return toDto(trainer);
    }

    /** Weekly shifts, same rules as gym timings (Q5). */
    @Transactional
    public TrainerDto setShifts(UUID gymId, UUID trainerId, OpeningHours shifts) {
        String problem = shifts.problem();
        if (problem != null) {
            throw ApiException.badRequest("shifts", problem);
        }
        Staff trainer = trainer(gymId, trainerId);
        trainer.setShifts(json.writeValueAsString(shifts.tidy()));
        return toDto(trainer);
    }

    /** A trainer of this gym (not the owner), or 404. Used by PT too. */
    @Transactional(readOnly = true)
    public Staff trainer(UUID gymId, UUID trainerId) {
        return staffRepository.findByIdAndGymId(trainerId, gymId)
            .filter(s -> s.getRole() == Staff.Role.TRAINER)
            .orElseThrow(() -> ApiException.notFound("trainer not found"));
    }

    @Transactional(readOnly = true)
    public TrainerDto me(UUID gymId, UUID staffId) {
        return toDto(trainer(gymId, staffId));
    }

    private TrainerInvite usableInvite(String token) {
        return invites.findByTokenHash(RefreshTokenService.hash(token == null ? "" : token))
            .filter(i -> i.usable(clock.instant()))
            .orElseThrow(() -> ApiException.notFound(BAD_INVITE));
    }

    private TrainerDto toDto(Staff s) {
        OpeningHours shifts = s.getShifts() == null ? null : json.readValue(s.getShifts(), OpeningHours.class);
        return new TrainerDto(s.getId(), s.getName(), s.getPhone(), s.getEmail(), s.isActive(), shifts);
    }
}
