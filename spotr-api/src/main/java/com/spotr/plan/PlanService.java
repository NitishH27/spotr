package com.spotr.plan;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.spotr.common.ApiException;
import com.spotr.plan.PlanDtos.PlanDto;
import com.spotr.plan.PlanDtos.PlanRequest;

/** Plans (PRD-002 §5.1–5.3). Every method gets the gym id from the caller's token, never from the request. */
@Service
public class PlanService {

    static final String NAME_TAKEN = "you already have a plan with this name";

    private final PlanRepository plans;

    public PlanService(PlanRepository plans) {
        this.plans = plans;
    }

    @Transactional(readOnly = true)
    public List<PlanDto> list(UUID gymId, boolean archived) {
        return plans.findAllByGymIdAndArchivedOrderByNameAsc(gymId, archived).stream().map(PlanDto::from).toList();
    }

    @Transactional
    public PlanDto create(UUID gymId, PlanRequest req) {
        checkDuration(req);
        if (plans.existsByGymIdAndNameAndArchivedFalse(gymId, req.name())) {
            throw ApiException.conflict("name", NAME_TAKEN);
        }
        Plan plan = new Plan(gymId);
        plan.setDetails(req.name(), req.durationCount(), req.durationUnit(), req.priceMinor());
        return PlanDto.from(plans.save(plan));
    }

    /** Changes the plan for new memberships only: existing memberships keep their own copies (grill Q3). */
    @Transactional
    public PlanDto update(UUID gymId, UUID planId, PlanRequest req) {
        checkDuration(req);
        Plan plan = load(gymId, planId);
        if (!plan.isArchived() && plans.existsByGymIdAndNameAndArchivedFalseAndIdNot(gymId, req.name(), planId)) {
            throw ApiException.conflict("name", NAME_TAKEN);
        }
        plan.setDetails(req.name(), req.durationCount(), req.durationUnit(), req.priceMinor());
        return PlanDto.from(plan);
    }

    @Transactional
    public PlanDto archive(UUID gymId, UUID planId) {
        Plan plan = load(gymId, planId);
        plan.setArchived(true);
        return PlanDto.from(plan);
    }

    @Transactional
    public PlanDto restore(UUID gymId, UUID planId) {
        Plan plan = load(gymId, planId);
        if (plan.isArchived() && plans.existsByGymIdAndNameAndArchivedFalse(gymId, plan.getName())) {
            throw ApiException.conflict(null, "an active plan already has this name; rename one of them first");
        }
        plan.setArchived(false);
        return PlanDto.from(plan);
    }

    /** For new memberships: the gym's own plan (else 404) that isn't archived (else 400 under planId). */
    @Transactional(readOnly = true)
    public Plan forNewMembership(UUID gymId, UUID planId) {
        Plan plan = load(gymId, planId);
        if (plan.isArchived()) {
            throw ApiException.badRequest("planId", "this plan is archived; pick another");
        }
        return plan;
    }

    /** The plan's price today if it's still offered (not archived); empty otherwise. For "renew now" (PRD-004 Q8). */
    @Transactional(readOnly = true)
    public java.util.Optional<Long> currentPrice(UUID gymId, UUID planId) {
        return plans.findByIdAndGymId(planId, gymId).filter(p -> !p.isArchived()).map(Plan::getPriceMinor);
    }

    private Plan load(UUID gymId, UUID planId) {
        return plans.findByIdAndGymId(planId, gymId).orElseThrow(() -> ApiException.notFound("plan not found"));
    }

    private static void checkDuration(PlanRequest req) {
        if (req.durationCount() > req.durationUnit().max()) {
            throw ApiException.badRequest("durationCount",
                req.durationUnit().max() + " " + req.durationUnit().name().toLowerCase() + " at most");
        }
    }
}
