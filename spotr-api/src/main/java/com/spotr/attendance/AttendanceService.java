package com.spotr.attendance;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.spotr.attendance.AttendanceDtos.CheckInResult;
import com.spotr.attendance.AttendanceDtos.Today;
import com.spotr.attendance.AttendanceDtos.TodayRow;
import com.spotr.common.ApiException;
import com.spotr.common.Dates;
import com.spotr.config.TimeConfig;
import com.spotr.gym.GymService;
import com.spotr.member.Member;
import com.spotr.member.MemberDtos.InactiveRow;
import com.spotr.member.MemberDtos.MemberDetail;
import com.spotr.member.MemberService;
import com.spotr.member.Membership;

/** Check-ins (PRD-005). The gym always comes from the caller's token. */
@Service
public class AttendanceService {

    static final Set<Integer> INACTIVE_DAYS = Set.of(7, 14, 30);

    private final CheckInRepository checkIns;
    private final MemberService memberService;
    private final GymService gymService;
    private final Clock clock;

    public AttendanceService(CheckInRepository checkIns, MemberService memberService, GymService gymService, Clock clock) {
        this.checkIns = checkIns;
        this.memberService = memberService;
        this.gymService = gymService;
        this.clock = clock;
    }

    /**
     * A member scanned the poster (§5.3): the code must be their own gym's, and their plan must have started and
     * not ended. A second scan today answers "already" instead of adding a row.
     */
    @Transactional
    public CheckInResult memberCheckIn(UUID gymId, UUID memberId, String code) {
        if (!gymService.gymIdForCheckinCode(code.strip().toLowerCase()).map(gymId::equals).orElse(false)) {
            throw ApiException.badRequest("code", "this QR is for a different gym");
        }
        Member member = memberService.member(gymId, memberId);
        if (member.isArchived()) {
            throw ApiException.unauthorized("please sign in again");
        }
        LocalDate today = TimeConfig.gymToday(clock);
        if (memberService.membershipOn(gymId, memberId, today).isPresent()) {
            return checkInToday(gymId, memberId, today, CheckInSource.MEMBER, null);
        }
        // no plan covers today: the latest one explains why (not started yet, or ended)
        Membership plan = memberService.latestMembership(gymId, memberId)
            .orElseThrow(() -> ApiException.conflict(null, "you don't have a plan yet. ask at the desk."));
        if (today.isBefore(plan.getStartDate())) {
            throw ApiException.conflict(null, "your plan starts on " + Dates.shortDate(plan.getStartDate()));
        }
        if (today.isAfter(plan.getEndDate())) {
            throw ApiException.conflict(null, "your plan ended on " + Dates.shortDate(plan.getEndDate()) + ". renew at the desk to check in.");
        }
        return checkInToday(gymId, memberId, today, CheckInSource.MEMBER, null);
    }

    /** The desk checks a member in, whatever their plan (Q4). Repeats are harmless. */
    @Transactional
    public MemberDetail staffCheckIn(UUID gymId, UUID staffId, UUID memberId) {
        Member member = memberService.member(gymId, memberId);
        if (member.isArchived()) {
            throw ApiException.conflict(null, "restore this member first");
        }
        checkInToday(gymId, memberId, TimeConfig.gymToday(clock), CheckInSource.STAFF, staffId);
        return memberService.get(gymId, memberId);
    }

    /** Removes today's check-in only (Q10). */
    @Transactional
    public MemberDetail undoToday(UUID gymId, UUID memberId) {
        memberService.member(gymId, memberId);
        CheckIn today = checkIns.findByGymIdAndMemberIdAndCheckedInOn(gymId, memberId, TimeConfig.gymToday(clock))
            .orElseThrow(() -> ApiException.notFound("no check-in today"));
        checkIns.delete(today);
        return memberService.get(gymId, memberId);
    }

    @Transactional(readOnly = true)
    public Today today(UUID gymId) {
        LocalDate day = TimeConfig.gymToday(clock);
        List<TodayRow> rows = checkIns.forDay(gymId, day).stream()
            .map(r -> new TodayRow(r.getMemberId(), r.getName(), r.getCheckedInAt(), r.getSource().name())).toList();
        return new Today(day, rows.size(), rows);
    }

    @Transactional(readOnly = true)
    public List<InactiveRow> inactive(UUID gymId, int days) {
        if (!INACTIVE_DAYS.contains(days)) {
            throw ApiException.badRequest("days", "pick 7, 14 or 30 days");
        }
        return memberService.inactive(gymId, days);
    }

    private CheckInResult checkInToday(UUID gymId, UUID memberId, LocalDate today, CheckInSource source, UUID staffId) {
        var existing = checkIns.findByGymIdAndMemberIdAndCheckedInOn(gymId, memberId, today);
        boolean already = existing.isPresent();
        Instant at = existing.map(CheckIn::getCheckedInAt)
            .orElseGet(() -> checkIns.save(new CheckIn(gymId, memberId, today, clock.instant(), source, staffId)).getCheckedInAt());
        long visits = checkIns.countByGymIdAndMemberIdAndCheckedInOnBetween(gymId, memberId, today.withDayOfMonth(1), today);
        return new CheckInResult(already, at, visits);
    }
}
