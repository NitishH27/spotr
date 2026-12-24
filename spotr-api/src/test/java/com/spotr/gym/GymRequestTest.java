package com.spotr.gym;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import com.spotr.gym.GymDtos.GymRequest;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

class GymRequestTest {

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();

    @AfterAll
    static void close() {
        FACTORY.close();
    }

    static GymRequest request(String slug, String pincode, String upiId) {
        return new GymRequest("Iron House", slug, "12 MG Road", "", "Pune", pincode, upiId, null,
            OpeningHoursTest.everyDay(OpeningHoursTest.open("05:30", "11:00")));
    }

    private static Set<String> badFields(GymRequest req) {
        return FACTORY.getValidator().validate(req).stream()
            .map(v -> v.getPropertyPath().toString()).collect(Collectors.toSet());
    }

    @Test
    void validRequestPassesAndBlankOptionalsBecomeNull() {
        GymRequest req = request("iron-house", "411001", "  ");
        assertThat(badFields(req)).isEmpty();
        assertThat(req.area()).isNull();
        assertThat(req.upiId()).isNull();
    }

    @Test
    void slugRules() {
        assertThat(badFields(request("Iron-House", "411001", null))).isEmpty(); // lowercased first
        assertThat(badFields(request("ab", "411001", null))).containsExactly("slug");
        assertThat(badFields(request("a".repeat(41), "411001", null))).containsExactly("slug");
        assertThat(badFields(request("iron house", "411001", null))).containsExactly("slug");
        assertThat(badFields(request("iron_house", "411001", null))).containsExactly("slug");
    }

    @Test
    void pincodeRules() {
        assertThat(badFields(request("iron-house", "011001", null))).containsExactly("pincode");
        assertThat(badFields(request("iron-house", "41100", null))).containsExactly("pincode");
        assertThat(badFields(request("iron-house", "41100a", null))).containsExactly("pincode");
    }

    @Test
    void badTimeInsideARangeIsCaught() {
        GymRequest req = new GymRequest("Iron House", "iron-house", "12 MG Road", null, "Pune", "411001", null, null,
            OpeningHoursTest.everyDay(OpeningHoursTest.open("25:00", "11:00")));
        assertThat(badFields(req)).contains("openingHours.mon.ranges[0].from");
    }

    @Test
    void upiIdRules() {
        assertThat(badFields(request("iron-house", "411001", "irongym@okaxis"))).isEmpty();
        assertThat(badFields(request("iron-house", "411001", "iron.gym-1@ybl"))).isEmpty();
        assertThat(badFields(request("iron-house", "411001", "irongym"))).containsExactly("upiId");
        assertThat(badFields(request("iron-house", "411001", "irongym@"))).containsExactly("upiId");
        assertThat(badFields(request("iron-house", "411001", "iron gym@okaxis"))).containsExactly("upiId");
    }
}
