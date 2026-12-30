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
import com.spotr.common.Colours;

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
        Gym gym = new Gym(req.slug(), newCheckinCode());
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

    /** The gym's brand colours (PRD-010, owner only). {@code Colours.NONE} resets to the default. */
    @Transactional
    public GymDto setColours(UUID gymId, Colours colours) {
        Gym gym = gyms.findById(gymId).orElseThrow(() -> ApiException.notFound("set up your gym first"));
        gym.setColours(colours);
        return toDto(gym);
    }

    /** The gym behind a public page link (PRD-007). Callers choose what to show; this DTO still has the UPI ID. */
    @Transactional(readOnly = true)
    public Optional<GymDto> findBySlug(String slug) {
        return gyms.findBySlug(slug).map(this::toDto);
    }

    /** The gym's secret check-in code, for the poster (owner only). */
    @Transactional(readOnly = true)
    public String checkinCode(UUID gymId) {
        return gyms.findById(gymId).orElseThrow(() -> ApiException.notFound("set up your gym first")).getCheckinCode();
    }

    /** A new check-in code: every printed poster with the old one stops working (PRD-005 Q5). */
    @Transactional
    public String regenerateCheckinCode(UUID gymId) {
        Gym gym = gyms.findById(gymId).orElseThrow(() -> ApiException.notFound("set up your gym first"));
        gym.setCheckinCode(newCheckinCode());
        return gym.getCheckinCode();
    }

    /** For member check-in: which gym this code belongs to (empty if none). */
    @Transactional(readOnly = true)
    public java.util.Optional<UUID> gymIdForCheckinCode(String code) {
        return gyms.findByCheckinCode(code).map(Gym::getId);
    }

    private static final java.security.SecureRandom RANDOM = new java.security.SecureRandom();
    private static final String ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789";

    /** 10 random letters/digits: 36^10 ≈ 3.6 × 10^15 possibilities, so it can't be guessed. */
    static String newCheckinCode() {
        StringBuilder sb = new StringBuilder(10);
        for (int i = 0; i < 10; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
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
            json.readValue(gym.getOpeningHoursJson(), OpeningHours.class), gym.getColours());
    }
}
