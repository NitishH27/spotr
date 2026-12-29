package com.spotr.pt;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.spotr.common.ApiException;
import com.spotr.config.TimeConfig;
import com.spotr.member.Member;
import com.spotr.member.MemberDtos.MemberDetail;
import com.spotr.member.MemberService;
import com.spotr.payment.Payment;
import com.spotr.payment.PaymentRepository;
import com.spotr.pt.PtDtos.MyClientRow;
import com.spotr.pt.PtDtos.SellRequest;
import com.spotr.staff.Staff;
import com.spotr.trainer.TrainerService;

/** PT packages and sessions (PRD-006 Ã‚Â§5.6Ã¢â‚¬â€œ5.8). Gym from the token; trainers only touch their own packages. */
@Service
public class PtService {

    private final PtPackageRepository packages;
    private final PtSessionRepository sessions;
    private final PaymentRepository payments;
    private final MemberService memberService;
    private final TrainerService trainerService;
    private final Clock clock;

    public PtService(PtPackageRepository packages, PtSessionRepository sessions, PaymentRepository payments,
                     MemberService memberService, TrainerService trainerService, Clock clock) {
        this.packages = packages;
        this.sessions = sessions;
        this.payments = payments;
        this.memberService = memberService;
        this.trainerService = trainerService;
        this.clock = clock;
    }

    /** The owner sells a package; the full price is recorded as a payment right away (paid upfront, Q8). */
    @Transactional
    public MemberDetail sell(UUID gymId, UUID ownerId, UUID memberId, SellRequest req) {
        Member member = memberService.member(gymId, memberId);
        if (member.isArchived()) {
            throw ApiException.conflict(null, "restore this member first");
        }
        Staff trainer = trainerService.trainer(gymId, req.trainerId());
        if (!trainer.isActive()) {
            throw ApiException.badRequest("trainerId", "this trainer is turned off");
        }
        LocalDate today = TimeConfig.gymToday(clock);
        LocalDate start = req.startDate() != null ? req.startDate() : today;
        if (start.isAfter(today)) {
            throw ApiException.badRequest("startDate", "start today or earlier (it's paid on the start date)");
        }
        PtPackage pkg = packages.save(new PtPackage(gymId, memberId, trainer.getId(), req.sessions(), req.priceMinor(), start, ownerId));
        if (req.priceMinor() > 0) {
            payments.save(Payment.forPtPackage(gymId, pkg.getId(), memberId, req.priceMinor(), req.method(), start, ownerId));
        }
        return memberService.get(gymId, memberId);
    }

    /** Uses one session today. Owner, or the package's own trainer (Q6). */
    @Transactional
    public MemberDetail logSession(UUID gymId, UUID staffId, boolean owner, UUID packageId) {
        PtPackage pkg = packages.findForUpdateByIdAndGymId(packageId, gymId).orElseThrow(() -> ApiException.notFound("package not found"));
        requireOwnerOrTrainer(owner, staffId, pkg);
        if (sessions.countByGymIdAndPackageId(gymId, packageId) >= pkg.getSessionsTotal()) {
            throw ApiException.conflict(null, "no sessions left");
        }
        sessions.save(new PtSession(gymId, packageId, TimeConfig.gymToday(clock), staffId));
        return memberService.get(gymId, pkg.getMemberId());
    }

    /** Removes a session logged today (a mistake, Q10). */
    @Transactional
    public MemberDetail deleteSession(UUID gymId, UUID staffId, boolean owner, UUID sessionId) {
        PtSession session = sessions.findByIdAndGymId(sessionId, gymId).orElseThrow(() -> ApiException.notFound("session not found"));
        PtPackage pkg = packages.findByIdAndGymId(session.getPackageId(), gymId).orElseThrow();
        requireOwnerOrTrainer(owner, staffId, pkg);
        if (!session.getSessionOn().equals(TimeConfig.gymToday(clock))) {
            throw ApiException.conflict(null, "only today's sessions can be removed");
        }
        sessions.delete(session);
        return memberService.get(gymId, pkg.getMemberId());
    }

    /** A trainer's PT clients with sessions used (Q12). */
    @Transactional(readOnly = true)
    public List<MyClientRow> mine(UUID gymId, UUID trainerId) {
        return packages.findAllByGymIdAndTrainerIdOrderByStartDateDesc(gymId, trainerId).stream()
            .map(p -> new MyClientRow(p.getId(), p.getMemberId(), memberService.member(gymId, p.getMemberId()).getName(),
                p.getSessionsTotal(), (int) sessions.countByGymIdAndPackageId(gymId, p.getId()), p.getStartDate()))
            .toList();
    }

    private static void requireOwnerOrTrainer(boolean owner, UUID staffId, PtPackage pkg) {
        if (!owner && !pkg.getTrainerId().equals(staffId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, null, "this is another trainer's client");
        }
    }
}
