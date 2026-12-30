package com.spotr.lead;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.spotr.common.ApiException;
import com.spotr.common.PhoneNumbers;
import com.spotr.config.TimeConfig;
import com.spotr.gym.GymDtos.GymDto;
import com.spotr.gym.GymService;
import com.spotr.lead.LeadDtos.LeadDto;
import com.spotr.lead.LeadDtos.LeadSummary;
import com.spotr.lead.LeadDtos.PublicGym;
import com.spotr.lead.LeadDtos.PublicPlan;
import com.spotr.lead.LeadDtos.TrialRequest;
import com.spotr.plan.PlanService;

/** The public gym page, free-trial requests, and the owner's list of them (PRD-007). */
@Service
public class LeadService {

    static final int MAX_PER_PHONE_PER_DAY = 3;
    static final int MAX_PER_IP_PER_DAY = 10;   // all gyms; replaces the per-gym cap, which let one person switch the form off
    static final int MAX_DAYS_AHEAD = 14;

    private final LeadRepository leads;
    private final GymService gyms;
    private final PlanService plans;
    private final Clock clock;

    public LeadService(LeadRepository leads, GymService gyms, PlanService plans, Clock clock) {
        this.leads = leads;
        this.gyms = gyms;
        this.plans = plans;
        this.clock = clock;
    }

    /** The public page: the gym's details and current plans, cheapest first. */
    @Transactional(readOnly = true)
    public PublicGym publicPage(String slug) {
        GymDto g = gym(slug);
        List<PublicPlan> current = plans.list(g.id(), false).stream()
            .map(p -> new PublicPlan(p.name(), p.durationCount(), p.durationUnit(), p.priceMinor()))
            .sorted(Comparator.comparingLong(PublicPlan::priceMinor))
            .toList();
        return new PublicGym(g.name(), g.slug(), g.addressLine(), g.area(), g.city(), g.pincode(), g.contactPhone(),
            g.openingHours(), current, g.colours());
    }

    /** Saves a free-trial request after the spam guards (Q6). */
    @Transactional
    public void requestTrial(String slug, TrialRequest req, String ip) {
        GymDto g = gym(slug);
        if (req.website() != null && !req.website().isBlank()) {
            return; // honeypot filled in: a bot. Pretend it worked so it learns nothing.
        }
        LocalDate today = TimeConfig.gymToday(clock);
        if (req.preferredDate().isBefore(today) || req.preferredDate().isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            throw ApiException.badRequest("preferredDate", "pick a day in the next 2 weeks");
        }
        String phone = PhoneNumbers.normalize(req.phone());
        Instant now = clock.instant();
        Instant startOfDay = today.atStartOfDay(TimeConfig.GYM_ZONE).toInstant();
        if (leads.countByGymIdAndPhoneAndCreatedAtGreaterThanEqual(g.id(), phone, startOfDay) >= MAX_PER_PHONE_PER_DAY) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, null, "you've already asked today. the gym will call you soon.");
        }
        if (leads.countByRequestIpAndCreatedAtGreaterThanEqual(ip, startOfDay) >= MAX_PER_IP_PER_DAY) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, null, "too many requests from this network today. try calling the gym.");
        }
        String note = req.note() == null || req.note().isBlank() ? null : req.note().trim();
        leads.save(new Lead(g.id(), req.name().trim(), phone, req.preferredDate(), note, now, ip));
    }

    /** The owner's list. OPEN = NEW + CONTACTED; ALL = everything. Newest 200 (Q13). */
    @Transactional(readOnly = true)
    public List<LeadDto> list(UUID gymId, String filter) {
        Set<LeadStatus> statuses = switch (filter == null ? "OPEN" : filter) {
            case "OPEN" -> EnumSet.of(LeadStatus.NEW, LeadStatus.CONTACTED);
            case "ALL" -> EnumSet.allOf(LeadStatus.class);
            default -> {
                try {
                    yield EnumSet.of(LeadStatus.valueOf(filter));
                } catch (IllegalArgumentException e) {
                    throw ApiException.badRequest("status", "unknown filter");
                }
            }
        };
        return leads.findTop200ByGymIdAndStatusInOrderByCreatedAtDesc(gymId, statuses).stream().map(LeadDto::of).toList();
    }

    @Transactional
    public LeadDto setStatus(UUID gymId, UUID leadId, LeadStatus status) {
        Lead lead = leads.findByIdAndGymId(leadId, gymId).orElseThrow(() -> ApiException.notFound("trial request not found"));
        lead.setStatus(status, clock.instant());
        return LeadDto.of(lead);
    }

    @Transactional(readOnly = true)
    public LeadSummary summary(UUID gymId) {
        return new LeadSummary(leads.countByGymIdAndStatus(gymId, LeadStatus.NEW));
    }

    private GymDto gym(String slug) {
        return gyms.findBySlug(slug).orElseThrow(() -> ApiException.notFound("no gym at this link"));
    }
}
