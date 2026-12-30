package com.spotr.member;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.spotr.common.ApiException;
import com.spotr.common.PhoneNumbers;
import com.spotr.config.TimeConfig;
import com.spotr.attendance.CheckIn;
import com.spotr.attendance.CheckInRepository;
import com.spotr.gym.GymDtos.GymDto;
import com.spotr.gym.GymService;
import com.spotr.member.MemberDtos.MemberDetail;
import com.spotr.member.MemberDtos.InactiveRow;
import com.spotr.member.MemberDtos.MemberHome;
import com.spotr.member.MemberDtos.PaymentHistoryRow;
import com.spotr.member.MemberDtos.SignInChoice;
import com.spotr.member.MemberDtos.MemberPage;
import com.spotr.member.MemberDtos.MemberRequest;
import com.spotr.member.MemberDtos.MemberRow;
import com.spotr.member.MemberDtos.MemberSummary;
import com.spotr.member.MemberDtos.MembershipDto;
import com.spotr.member.MemberDtos.MembershipRequest;
import com.spotr.member.MemberRepository.SummaryView;
import com.spotr.payment.Payment;
import com.spotr.payment.PaymentDtos.PaymentDto;
import com.spotr.payment.PaymentDtos.PaymentRequest;
import com.spotr.payment.PaymentRepository;
import com.spotr.payment.PaymentRules;
import com.spotr.plan.Plan;
import com.spotr.plan.PlanService;
import com.spotr.pt.PtReader;
import com.spotr.common.Colours;

/** Members and their memberships (PRD-002 §5.4–5.16). The gym id always comes from the caller's token. */
@Service
public class MemberService {

    static final int PAGE_SIZE = 50;
    static final Set<String> STATUSES = Set.of("ACTIVE", "EXPIRING", "EXPIRED", "NO_PLAN");
    static final LocalDate EARLIEST_BIRTH = LocalDate.of(1920, 1, 1);

    private final MemberRepository members;
    private final MembershipRepository memberships;
    private final PlanService planService;
    private final PaymentRepository payments;
    private final GymService gymService;
    private final CheckInRepository checkIns;
    private final PtReader ptReader;
    private final Clock clock;

    public MemberService(MemberRepository members, MembershipRepository memberships, PlanService planService,
                         PaymentRepository payments, GymService gymService, CheckInRepository checkIns,
                         PtReader ptReader, Clock clock) {
        this.ptReader = ptReader;
        this.gymService = gymService;
        this.checkIns = checkIns;
        this.members = members;
        this.memberships = memberships;
        this.planService = planService;
        this.payments = payments;
        this.clock = clock;
    }

    /** Adds a member, and their first membership if one was chosen (a member may have no plan, grill Q1). */
    @Transactional
    public MemberDetail create(UUID gymId, UUID staffId, MemberRequest req) {
        String phone = PhoneNumbers.normalize(req.phone());
        checkPhoneFree(gymId, phone, null);
        Member member = new Member(gymId);
        apply(member, req, phone);
        member = members.save(member);
        if (req.membership() != null) {
            addMembership(member, staffId, req.membership());
        }
        return detail(member);
    }

    @Transactional
    public MemberDetail update(UUID gymId, UUID memberId, MemberRequest req) {
        Member member = load(gymId, memberId);
        String phone = PhoneNumbers.normalize(req.phone());
        checkPhoneFree(gymId, phone, memberId);
        apply(member, req, phone);
        return detail(member);
    }

    @Transactional
    public MemberDetail setArchived(UUID gymId, UUID memberId, boolean archived) {
        Member member = load(gymId, memberId);
        member.setArchived(archived);
        return detail(member);
    }

    /** "Start a plan": a new membership after the latest one ends (no overlaps, grill Q11). */
    @Transactional
    public MemberDetail startPlan(UUID gymId, UUID staffId, UUID memberId, MembershipRequest req) {
        Member member = load(gymId, memberId);
        if (member.isArchived()) {
            throw ApiException.conflict(null, "restore this member first");
        }
        addMembership(member, staffId, req);
        return detail(member);
    }

    /** Removes a membership added by mistake. Only the latest may go, so history never gets a hole (grill Q11). */
    @Transactional
    public void removeMembership(UUID gymId, UUID memberId, UUID membershipId) {
        load(gymId, memberId);
        Membership target = memberships.findByIdAndGymIdAndMemberId(membershipId, gymId, memberId)
            .orElseThrow(() -> ApiException.notFound("plan not found"));
        Membership latest = memberships.findFirstByGymIdAndMemberIdOrderByEndDateDesc(gymId, memberId).orElseThrow();
        if (!latest.getId().equals(target.getId())) {
            throw ApiException.conflict(null, "only the latest plan can be removed");
        }
        // any payment, even a voided one, is money history that must stay attached (PRD-003 Q11)
        if (payments.existsByGymIdAndMembershipId(gymId, membershipId)) {
            throw ApiException.conflict(null, "this plan has payments, so it can't be removed");
        }
        memberships.delete(target);
    }

    @Transactional(readOnly = true)
    public MemberDetail get(UUID gymId, UUID memberId) {
        return detail(load(gymId, memberId));
    }

    /**
     * The member list. {@code status} is ACTIVE / EXPIRING / EXPIRED / NO_PLAN / ARCHIVED or blank for "all".
     * {@code q} matches part of the name, or (if it has digits) part of the phone.
     */
    @Transactional(readOnly = true)
    public MemberPage list(UUID gymId, String q, String status, String sort, int page) {
        boolean archived = "ARCHIVED".equals(status);
        String statusFilter = archived || status == null || status.isBlank() ? "" : status;
        if (!statusFilter.isEmpty() && !STATUSES.contains(statusFilter)) {
            throw ApiException.badRequest("status", "unknown status");
        }
        String query = q == null ? "" : q.strip();
        String name = escapeLike(query);
        String digits = query.replaceAll("\\D", "");
        String sortBy = "endDate".equals(sort) ? "endDate" : "name";
        int safePage = Math.max(page, 0);
        LocalDate today = TimeConfig.gymToday(clock);

        var rows = members.findPage(gymId, today, archived, statusFilter, name, digits, sortBy, safePage * PAGE_SIZE, PAGE_SIZE)
            .stream()
            .map(r -> new MemberRow(r.getId(), r.getName(), r.getPhone(), r.getStatus(), r.getPlanName(), r.getEndDate()))
            .toList();
        long total = members.countPage(gymId, today, archived, statusFilter, name, digits);
        return new MemberPage(rows, total, safePage, PAGE_SIZE);
    }

    @Transactional(readOnly = true)
    public MemberSummary summary(UUID gymId) {
        SummaryView s = members.summary(gymId, TimeConfig.gymToday(clock));
        return new MemberSummary(s.getActive(), s.getExpiring(), s.getExpired(), s.getNoPlan());
    }

    private void addMembership(Member member, UUID staffId, MembershipRequest req) {
        Plan plan = planService.forNewMembership(member.getGymId(), req.planId());
        LocalDate today = TimeConfig.gymToday(clock);
        LocalDate latestEnd = memberships.findFirstByGymIdAndMemberIdOrderByEndDateDesc(member.getGymId(), member.getId())
            .map(Membership::getEndDate).orElse(null);
        LocalDate start = req.startDate() != null ? req.startDate() : MembershipDates.defaultStart(today, latestEnd);
        String problem = MembershipDates.startProblem(start, today, latestEnd);
        if (problem != null) {
            throw ApiException.badRequest("startDate", problem);
        }
        long fee = req.joiningFeeMinor() == null ? 0 : req.joiningFeeMinor();
        long discount = req.discountMinor() == null ? 0 : req.discountMinor();
        PaymentRules.checkAdjustments(plan.getPriceMinor(), fee, discount);
        Membership membership = memberships.save(new Membership(member, plan, start, fee, discount, staffId));
        PaymentRequest pay = req.payment();
        if (pay != null) {
            // same transaction: if the payment is refused, the new membership is rolled back too (PRD-003 Q10)
            LocalDate paidOn = pay.paidOn() != null ? pay.paidOn() : today;
            PaymentRules.check(pay.amountMinor(), paidOn, membership.dueMinor(), today);
            payments.save(new Payment(member.getGymId(), membership.getId(), member.getId(), pay.amountMinor(),
                pay.method(), paidOn, pay.note(), staffId));
        }
    }

    /** Member sign-in (PRD-004 Q2): every gym where this phone is a non-archived member. Cross-gym on purpose. */
    @Transactional(readOnly = true)
    public List<SignInChoice> signInChoices(String phoneE164) {
        return members.findAllByPhoneAndArchivedFalse(phoneE164).stream()
            .map(m -> new SignInChoice(m.getId(), m.getGymId(),
                gymService.find(m.getGymId()).map(GymDto::name).orElse(""), m.getName()))
            .toList();
    }

    /** For member token refresh: the member if they still exist and aren't archived (PRD-004 §5.5). */
    @Transactional(readOnly = true)
    public java.util.Optional<Member> activeMember(UUID memberId) {
        return members.findById(memberId).filter(m -> !m.isArchived());
    }

    /** The member page (PRD-004 §5.6). Member and gym both come from the member's own token. */
    @Transactional(readOnly = true)
    public MemberHome home(UUID gymId, UUID memberId) {
        Member member = load(gymId, memberId);
        if (member.isArchived()) {
            throw ApiException.unauthorized("please sign in again");
        }
        MemberDetail d = detail(member);
        MembershipDto latest = d.memberships().isEmpty() ? null : d.memberships().get(0);
        Long renew = null;
        if (latest != null && latest.balanceMinor() == 0 && ("EXPIRING".equals(d.status()) || "EXPIRED".equals(d.status()))) {
            renew = planService.currentPrice(gymId, latest.planId()).orElse(latest.priceMinor());
        }
        List<PaymentHistoryRow> history = d.memberships().stream()
            .flatMap(ms -> ms.payments().stream().filter(p -> !p.voided())
                .map(p -> new PaymentHistoryRow(p.amountMinor(), p.method(), p.paidOn(), ms.planName())))
            .sorted(java.util.Comparator.comparing(PaymentHistoryRow::paidOn).reversed())
            .limit(20)
            .toList();
        return new MemberHome(member.getName(), member.getPhone(), gymService.find(gymId).orElseThrow(), d.status(),
            latest, renew, history, d.lastVisit(), d.visitsThisMonth(), d.checkedInToday(), member.getColours());
    }

    /** A member's own colours, over the gym's (PRD-010). {@code Colours.NONE} = use the gym's. */
    @Transactional
    public Colours setColours(UUID gymId, UUID memberId, Colours colours) {
        Member member = load(gymId, memberId);
        member.setColours(colours);
        return member.getColours();
    }

    /** For attendance: the member in this gym, or 404. */
    @Transactional(readOnly = true)
    public Member member(UUID gymId, UUID memberId) {
        return load(gymId, memberId);
    }

    /** For attendance: the member's latest membership, if any. */
    @Transactional(readOnly = true)
    public java.util.Optional<Membership> latestMembership(UUID gymId, UUID memberId) {
        return memberships.findFirstByGymIdAndMemberIdOrderByEndDateDesc(gymId, memberId);
    }

    /** For attendance: the plan running on {@code day}, if any (an early renewal may already be the latest). */
    @Transactional(readOnly = true)
    public java.util.Optional<Membership> membershipOn(UUID gymId, UUID memberId, java.time.LocalDate day) {
        return memberships.findFirstByGymIdAndMemberIdAndStartDateLessThanEqualAndEndDateGreaterThanEqual(gymId, memberId, day, day);
    }

    /** Members on a running plan with no visit since {@code today − days} (PRD-005 §5.7). */
    @Transactional(readOnly = true)
    public List<InactiveRow> inactive(UUID gymId, int days) {
        LocalDate today = TimeConfig.gymToday(clock);
        return members.inactive(gymId, today, today.minusDays(days)).stream()
            .map(r -> new InactiveRow(r.getId(), r.getName(), r.getPhone(), r.getStatus(), r.getLastVisit()))
            .toList();
    }

    /** {@link #membershipOf} with the row locked until the caller's transaction ends (payments, review fix). */
    @Transactional
    public Membership membershipForUpdate(UUID gymId, UUID memberId, UUID membershipId) {
        load(gymId, memberId);
        return memberships.findForUpdateByIdAndGymIdAndMemberId(membershipId, gymId, memberId)
            .orElseThrow(() -> ApiException.notFound("plan not found"));
    }

    /** For PaymentService: a membership of this member in this gym, or 404. */
    @Transactional(readOnly = true)
    public Membership membershipOf(UUID gymId, UUID memberId, UUID membershipId) {
        load(gymId, memberId);
        return memberships.findByIdAndGymIdAndMemberId(membershipId, gymId, memberId)
            .orElseThrow(() -> ApiException.notFound("plan not found"));
    }

    private void apply(Member member, MemberRequest req, String phone) {
        if (req.dateOfBirth() != null && req.dateOfBirth().isBefore(EARLIEST_BIRTH)) {
            throw ApiException.badRequest("dateOfBirth", "check the year");
        }
        String emergency = req.emergencyPhone() == null ? null : PhoneNumbers.normalize(req.emergencyPhone());
        member.setDetails(req.name(), phone, req.gender(), req.dateOfBirth(), emergency, req.notes());
    }

    /** One member per phone per gym, archived members included (grill Q6). {@code selfId} is skipped when editing. */
    private void checkPhoneFree(UUID gymId, String phone, UUID selfId) {
        members.findByGymIdAndPhone(gymId, phone)
            .filter(existing -> !existing.getId().equals(selfId))
            .ifPresent(existing -> {
                throw ApiException.conflict("phone", existing.isArchived()
                    ? "this number belongs to an archived member; restore them instead"
                    : "this number is already a member here");
            });
    }

    private MemberDetail detail(Member m) {
        // flush first so a membership saved in this same request is visible to the native status query
        members.flush();
        List<Membership> list = memberships.findAllByGymIdAndMemberIdOrderByEndDateDesc(m.getGymId(), m.getId());
        // one query for all payments of all this member's memberships, then grouped in Java (no query per membership)
        Map<UUID, List<PaymentDto>> byMembership = list.isEmpty() ? Map.of()
            : payments.findAllByGymIdAndMembershipIdInOrderByPaidOnDescCreatedAtDesc(m.getGymId(),
                    list.stream().map(Membership::getId).toList())
                .stream().collect(Collectors.groupingBy(Payment::getMembershipId,
                    Collectors.mapping(PaymentDto::from, Collectors.toList())));
        var history = list.stream().map(ms -> MembershipDto.from(ms, byMembership.getOrDefault(ms.getId(), List.of()))).toList();
        LocalDate today = TimeConfig.gymToday(clock);
        String status = members.statusOf(m.getGymId(), m.getId(), today);
        // visits (PRD-005 Q9): this calendar month in the gym's timezone, the last visit, and whether it was today
        LocalDate lastVisit = checkIns.findFirstByGymIdAndMemberIdOrderByCheckedInOnDesc(m.getGymId(), m.getId())
            .map(CheckIn::getCheckedInOn).orElse(null);
        long visits = checkIns.countByGymIdAndMemberIdAndCheckedInOnBetween(m.getGymId(), m.getId(), today.withDayOfMonth(1), today);
        return new MemberDetail(m.getId(), m.getName(), m.getPhone(), m.getGender(), m.getDateOfBirth(),
            m.getEmergencyPhone(), m.getNotes(), m.isArchived(), status, history, lastVisit, visits, today.equals(lastVisit),
            ptReader.forMember(m.getGymId(), m.getId()));
    }

    private Member load(UUID gymId, UUID memberId) {
        return members.findByIdAndGymId(memberId, gymId).orElseThrow(() -> ApiException.notFound("member not found"));
    }

    /** In LIKE, % _ and [ are wildcards; wrap them in [ ] so "50%" means the text "50%". */
    static String escapeLike(String s) {
        return s.replace("[", "[[]").replace("%", "[%]").replace("_", "[_]");
    }
}
