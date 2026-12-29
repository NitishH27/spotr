package com.spotr.attendance;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.spotr.attendance.AttendanceDtos.CheckInRequest;
import com.spotr.attendance.AttendanceDtos.CheckInResult;
import com.spotr.attendance.AttendanceDtos.Code;
import com.spotr.attendance.AttendanceDtos.Today;
import com.spotr.auth.JwtService;
import com.spotr.gym.GymService;
import com.spotr.member.MemberDtos.InactiveRow;
import com.spotr.member.MemberDtos.MemberDetail;

import jakarta.validation.Valid;

/** Check-ins for the owner (/api/app) and the member's own scan (/api/me). */
@RestController
public class AttendanceController {

    private final AttendanceService attendance;
    private final GymService gymService;

    public AttendanceController(AttendanceService attendance, GymService gymService) {
        this.attendance = attendance;
        this.gymService = gymService;
    }

    /** Member scanned the poster: 201 on the first check-in today, 200 when already checked in. */
    @PostMapping("/api/me/checkins")
    ResponseEntity<CheckInResult> memberCheckIn(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CheckInRequest req) {
        CheckInResult result = attendance.memberCheckIn(JwtService.requireGymId(jwt), JwtService.memberId(jwt), req.code());
        return ResponseEntity.status(result.alreadyCheckedIn() ? HttpStatus.OK : HttpStatus.CREATED).body(result);
    }

    @PostMapping("/api/app/members/{memberId}/checkins")
    MemberDetail staffCheckIn(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID memberId) {
        return attendance.staffCheckIn(JwtService.requireGymId(jwt), JwtService.staffId(jwt), memberId);   // owner or trainer
    }

    @DeleteMapping("/api/app/members/{memberId}/checkins/today")
    MemberDetail undoToday(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID memberId) {
        return attendance.undoToday(JwtService.requireGymId(jwt), memberId);   // owner or trainer
    }

    @GetMapping("/api/app/checkins/today")
    Today today(@AuthenticationPrincipal Jwt jwt) {
        return attendance.today(JwtService.requireGymId(jwt));   // owner or trainer
    }

    @GetMapping("/api/app/checkins/inactive")
    List<InactiveRow> inactive(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "7") int days) {
        return attendance.inactive(gym(jwt), days);
    }

    /** The poster's code (owner only); members only ever get it by scanning the poster. */
    @GetMapping("/api/app/checkins/code")
    Code code(@AuthenticationPrincipal Jwt jwt) {
        return new Code(gymService.checkinCode(gym(jwt)));
    }

    private static UUID gym(Jwt jwt) {
        JwtService.requireOwner(jwt);
        return JwtService.requireGymId(jwt);
    }
}
