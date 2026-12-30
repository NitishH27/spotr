package com.spotr.gym;

import java.util.Locale;
import java.util.UUID;

import com.spotr.common.IndianMobile;
import com.spotr.common.Colours;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class GymDtos {

    private GymDtos() {
    }

    static final String SLUG_PATTERN = "[a-z0-9-]{3,40}";

    /**
     * Body of POST and PUT /api/app/gym. Text is trimmed and blank optional fields become null before validation.
     * {@code slug} is required on create; on update it may be left out, and if sent must equal the current one.
     */
    public record GymRequest(
        @NotBlank(message = "enter your gym's name") @Size(min = 2, max = 60, message = "use 2 to 60 characters") String name,
        @Pattern(regexp = SLUG_PATTERN, message = "use 3 to 40 lowercase letters, numbers or hyphens") String slug,
        @NotBlank(message = "enter the street address") @Size(max = 120, message = "120 characters at most") String addressLine,
        @Size(max = 80, message = "80 characters at most") String area,
        @NotBlank(message = "enter the city") @Size(max = 60, message = "60 characters at most") String city,
        @NotBlank(message = "enter the PIN code") @Pattern(regexp = "[1-9]\\d{5}", message = "enter a 6-digit PIN code") String pincode,
        @Size(max = 100, message = "100 characters at most")
        @Pattern(regexp = "[a-zA-Z0-9._-]{2,}@[a-zA-Z]{2,}", message = "enter a UPI ID like yourgym@okaxis") String upiId,
        @IndianMobile String contactPhone,
        @NotNull(message = "add your opening hours") @Valid OpeningHours openingHours) {

        public GymRequest {
            name = clean(name);
            slug = slug == null ? null : clean(slug.toLowerCase(Locale.ROOT));
            addressLine = clean(addressLine);
            area = clean(area);
            city = clean(city);
            pincode = clean(pincode);
            upiId = clean(upiId);
            contactPhone = clean(contactPhone);
        }

        private static String clean(String s) {
            return s == null || s.isBlank() ? null : s.strip();
        }
    }

    public record GymDto(UUID id, String name, String slug, String addressLine, String area, String city,
                         String pincode, String upiId, String contactPhone, String timezone, OpeningHours openingHours,
                         Colours colours) {
    }

    public record SlugAvailability(boolean available) {
    }
}
