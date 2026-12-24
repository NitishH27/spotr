package com.spotr.gym;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

import com.spotr.TestAccounts;
import com.spotr.auth.StaffAuthController;

/** Gym setup, settings and tenancy against the local SQL Server (PRD-001 §5.8–5.11, §6). */
@SpringBootTest
@AutoConfigureMockMvc
class GymFlowTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @AfterEach
    void cleanUp() {
        TestAccounts.cleanUp(jdbc);
    }

    static String slug() {
        return "test-" + ThreadLocalRandom.current().nextLong(1_000_000_000L);
    }

    static String gymJson(String name, String slug, String upiId) {
        String day = "{\"open\":true,\"ranges\":[{\"from\":\"05:30\",\"to\":\"11:00\"},{\"from\":\"16:00\",\"to\":\"22:00\"}]}";
        String closed = "{\"open\":false,\"ranges\":[]}";
        return """
            {"name":"%s",%s"addressLine":"12 MG Road","area":"","city":"Pune","pincode":"411001",
             %s"openingHours":{"mon":%s,"tue":%s,"wed":%s,"thu":%s,"fri":%s,"sat":%s,"sun":%s}}"""
            .formatted(name, slug == null ? "" : "\"slug\":\"" + slug + "\",",
                upiId == null ? "" : "\"upiId\":\"" + upiId + "\",",
                day, day, day, day, day, day, closed);
    }

    /** A signed-up owner who has finished setup, holding a refreshed token that carries their gym id. */
    record Owner(String token, String slug) {
    }

    Owner ownerWithGym(String gymName) throws Exception {
        MockHttpServletResponse signup = TestAccounts.signup(mvc);
        String slug = slug();
        mvc.perform(post("/api/app/gym").header("Authorization", "Bearer " + TestAccounts.accessToken(signup))
                .contentType(MediaType.APPLICATION_JSON).content(gymJson(gymName, slug, null)))
            .andExpect(status().isCreated());
        MockHttpServletResponse refreshed = mvc.perform(post("/api/auth/staff/refresh")
            .cookie(signup.getCookie(StaffAuthController.COOKIE))).andReturn().getResponse();
        return new Owner(TestAccounts.accessToken(refreshed), slug);
    }

    @Test
    void newOwnerHasNoGymThenSetsOneUpWithoutUpi() throws Exception {
        String token = TestAccounts.accessToken(TestAccounts.signup(mvc));
        mvc.perform(get("/api/app/me").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.staff.role").value("OWNER"))
            .andExpect(jsonPath("$.gym").isEmpty());

        String slug = slug();
        mvc.perform(post("/api/app/gym").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(gymJson("Iron House", slug, null)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.slug").value(slug))
            .andExpect(jsonPath("$.upiId").isEmpty())
            .andExpect(jsonPath("$.area").isEmpty())
            .andExpect(jsonPath("$.timezone").value("Asia/Kolkata"))
            .andExpect(jsonPath("$.contactPhone").isString())
            .andExpect(jsonPath("$.openingHours.mon.ranges.length()").value(2))
            .andExpect(jsonPath("$.openingHours.sun.open").value(false));

        // Same (old) token: /me reads the gym from the database, so it's already there.
        mvc.perform(get("/api/app/me").header("Authorization", "Bearer " + token))
            .andExpect(jsonPath("$.gym.name").value("Iron House"));

        mvc.perform(post("/api/app/gym").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(gymJson("Second", slug(), null)))
            .andExpect(status().isConflict());
    }

    @Test
    void takenSlugAndBadFieldsShowUnderTheirFields() throws Exception {
        Owner first = ownerWithGym("First Gym");
        String token = TestAccounts.accessToken(TestAccounts.signup(mvc));

        mvc.perform(get("/api/app/gym/slug-available").param("slug", first.slug())
                .header("Authorization", "Bearer " + token))
            .andExpect(jsonPath("$.available").value(false));
        mvc.perform(get("/api/app/gym/slug-available").param("slug", slug())
                .header("Authorization", "Bearer " + token))
            .andExpect(jsonPath("$.available").value(true));

        mvc.perform(post("/api/app/gym").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(gymJson("Mine", first.slug(), null)))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errors.slug").value("this link is taken"));

        mvc.perform(post("/api/app/gym").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(gymJson("Mine", slug(), "not-a-upi")
                    .replace("411001", "011001")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.upiId").value("enter a UPI ID like yourgym@okaxis"))
            .andExpect(jsonPath("$.errors.pincode").value("enter a 6-digit PIN code"));

        mvc.perform(post("/api/app/gym").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(gymJson("Mine", slug(), null)
                    .replace("\"to\":\"11:00\"", "\"to\":\"17:00\"")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.openingHours").value("the times on monday overlap"));
    }

    @Test
    void settingsSaveButTheLinkIsLocked() throws Exception {
        Owner owner = ownerWithGym("Iron House");

        mvc.perform(put("/api/app/gym").header("Authorization", "Bearer " + owner.token())
                .contentType(MediaType.APPLICATION_JSON).content(gymJson("Iron House 2", owner.slug(), "irongym@okaxis")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Iron House 2"))
            .andExpect(jsonPath("$.upiId").value("irongym@okaxis"));

        mvc.perform(put("/api/app/gym").header("Authorization", "Bearer " + owner.token())
                .contentType(MediaType.APPLICATION_JSON).content(gymJson("Iron House", slug(), null)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.slug").value("your gym link can't be changed"));

        mvc.perform(get("/api/app/me").header("Authorization", "Bearer " + owner.token()))
            .andExpect(jsonPath("$.gym.slug").value(owner.slug()))
            .andExpect(jsonPath("$.gym.name").value("Iron House 2"));
    }

    @Test
    void ownerCanOnlyEverChangeTheirOwnGym() throws Exception {
        Owner a = ownerWithGym("Gym A");
        Owner b = ownerWithGym("Gym B");

        // A sends B's slug: refused, and the gym changed is still A's (the id comes from the token).
        mvc.perform(put("/api/app/gym").header("Authorization", "Bearer " + a.token())
                .contentType(MediaType.APPLICATION_JSON).content(gymJson("Hacked", b.slug(), null)))
            .andExpect(status().isBadRequest());
        mvc.perform(put("/api/app/gym").header("Authorization", "Bearer " + a.token())
                .contentType(MediaType.APPLICATION_JSON).content(gymJson("Gym A renamed", null, null)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.slug").value(a.slug()));

        mvc.perform(get("/api/app/me").header("Authorization", "Bearer " + b.token()))
            .andExpect(jsonPath("$.gym.name").value("Gym B"));
    }

    @Test
    void updateBeforeSetupIs404() throws Exception {
        String token = TestAccounts.accessToken(TestAccounts.signup(mvc));
        mvc.perform(put("/api/app/gym").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(gymJson("Nope", null, null)))
            .andExpect(status().isNotFound());
    }
}
