package com.spotr.gym;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.spotr.common.ApiException;
import com.spotr.common.PhoneNumbers;
import com.spotr.gym.GymDtos.GymDto;
import com.spotr.gym.GymDtos.GymRequest;
import com.spotr.staff.Staff;
import com.spotr.staff.StaffRepository;

import tools.jackson.databind.ObjectMapper;

/** Gym setup and settings (PRD-001 §5.8–5.11). One gym per owner (grill Q3). */
@Service
public class GymService {

    private final GymRepository gyms;
    private final StaffRepository staffRepository;
    private final ObjectMapper json;

    public GymService(GymRepository gyms, StaffRepository staffRepository, ObjectMapper json) {
        this.gyms = gyms;
        this.staffRepository = staffRepository;
        this.json = json;
    }

    @Transactional
    public GymDto create(UUID staffId, GymRequest req) {
        Staff owner = staffRepository.findById(staffId).orElseThrow(() -> ApiException.unauthorized("please sign in again"));
        if (owner.getGymId() != null) {
            throw ApiException.conflict(null, "your gym is already set up");
        }
        if (req.slug() == null) {
            throw ApiException.badRequest("slug", "pick a link for your gym");
        }
        if (gyms.existsBySlug(req.slug())) {
            throw ApiException.conflict("slug", "this link is taken");
        }
        Gym gym = new Gym(req.slug());
        apply(gym, req, owner.getPhone());
        gym = gyms.save(gym);
        owner.joinGym(gym.getId());
        return toDto(gym);
    }

    /** {@code gymId} always comes from the caller's token, never from the request, so an owner can only change their own gym. */
    @Transactional
    public GymDto update(UUID gymId, GymRequest req) {
        Gym gym = gyms.findById(gymId).orElseThrow(() -> ApiException.notFound("set up your gym first"));
        if (req.slug() != null && !req.slug().equals(gym.getSlug())) {
            throw ApiException.badRequest("slug", "your gym link can't be changed");
        }
        apply(gym, req, gym.getContactPhone());
        return toDto(gym);
    }

    @Transactional(readOnly = true)
    public Optional<GymDto> find(UUID gymId) {
        return gymId == null ? Optional.empty() : gyms.findById(gymId).map(this::toDto);
    }

    @Transactional(readOnly = true)
    public boolean slugAvailable(String slug) {
        return slug != null && slug.matches(GymDtos.SLUG_PATTERN) && !gyms.existsBySlug(slug);
    }

    private void apply(Gym gym, GymRequest req, String defaultPhone) {
        String problem = req.openingHours().problem();
        if (problem != null) {
            throw ApiException.badRequest("openingHours", problem);
        }
        String phone = req.contactPhone() == null ? defaultPhone : PhoneNumbers.normalize(req.contactPhone());
        gym.setDetails(req.name(), req.addressLine(), req.area(), req.city(), req.pincode(), req.upiId(), phone,
            json.writeValueAsString(req.openingHours().tidy()));
    }

    private GymDto toDto(Gym gym) {
        return new GymDto(gym.getId(), gym.getName(), gym.getSlug(), gym.getAddressLine(), gym.getArea(), gym.getCity(),
            gym.getPincode(), gym.getUpiId(), gym.getContactPhone(), gym.getTimezone(),
            json.readValue(gym.getOpeningHoursJson(), OpeningHours.class));
    }
}
