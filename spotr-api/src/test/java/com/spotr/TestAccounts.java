package com.spotr;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.ThreadLocalRandom;

import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.spotr.auth.StaffAuthController;

/**
 * Helpers for tests that run against the real local database.
 * Test accounts use the "@test.spotr" email domain so {@link #cleanUp} removes only test data.
 */
public final class TestAccounts {

    public static final String DOMAIN = "@test.spotr";

    private TestAccounts() {
    }

    public static String randomEmail() {
        return "t" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + DOMAIN;
    }

    public static String randomPhone() {
        return "9" + String.format("%09d", ThreadLocalRandom.current().nextLong(1_000_000_000L));
    }

    public static String randomSlug() {
        return "test-" + ThreadLocalRandom.current().nextLong(1_000_000_000L);
    }

    public static String signupJson(String email, String phone, String password) {
        return """
            {"name":"Test Owner","email":"%s","phone":"%s","password":"%s"}""".formatted(email, phone, password);
    }

    /** Signs up a fresh owner and returns the response (access token in the body, refresh token in the cookie). */
    public static MockHttpServletResponse signup(MockMvc mvc) throws Exception {
        return mvc.perform(post("/api/auth/staff/signup").contentType(MediaType.APPLICATION_JSON)
                .content(signupJson(randomEmail(), randomPhone(), "password123")))
            .andReturn().getResponse();
    }

    public static String accessToken(MockHttpServletResponse res) throws Exception {
        return JsonPath.read(res.getContentAsString(), "$.accessToken");
    }

    /** A gym setup body: mon–sat 05:30–11:00 and 16:00–22:00, sunday closed. Pass null to leave slug or UPI out. */
    public static String gymJson(String name, String slug, String upiId) {
        String day = "{\"open\":true,\"ranges\":[{\"from\":\"05:30\",\"to\":\"11:00\"},{\"from\":\"16:00\",\"to\":\"22:00\"}]}";
        String closed = "{\"open\":false,\"ranges\":[]}";
        return """
            {"name":"%s",%s"addressLine":"12 MG Road","area":"","city":"Pune","pincode":"411001",
             %s"openingHours":{"mon":%s,"tue":%s,"wed":%s,"thu":%s,"fri":%s,"sat":%s,"sun":%s}}"""
            .formatted(name, slug == null ? "" : "\"slug\":\"" + slug + "\",",
                upiId == null ? "" : "\"upiId\":\"" + upiId + "\",",
                day, day, day, day, day, day, closed);
    }

    /** A signed-up owner who has finished gym setup, holding a refreshed token that carries their gym id. */
    public record Owner(String token, String slug) {
        public String bearer() {
            return "Bearer " + token;
        }
    }

    public static Owner ownerWithGym(MockMvc mvc, String gymName) throws Exception {
        MockHttpServletResponse signup = signup(mvc);
        String slug = randomSlug();
        mvc.perform(post("/api/app/gym").header("Authorization", "Bearer " + accessToken(signup))
                .contentType(MediaType.APPLICATION_JSON).content(gymJson(gymName, slug, null)))
            .andExpect(status().isCreated());
        MockHttpServletResponse refreshed = mvc.perform(post("/api/auth/staff/refresh")
            .cookie(signup.getCookie(StaffAuthController.COOKIE))).andReturn().getResponse();
        return new Owner(accessToken(refreshed), slug);
    }

    /**
     * Deletes test owners and everything their gyms own, children first so no foreign key complains:
     * member codes → payments → PT sessions, PT packages, invites → check-ins → memberships → members (+ their refresh tokens, by cascade), plans → staff (and their refresh tokens, by cascade) → gyms.
     */
    public static void cleanUp(JdbcTemplate jdbc) {
        jdbc.update("""
            DECLARE @gyms TABLE (id UNIQUEIDENTIFIER);
            INSERT INTO @gyms SELECT gym_id FROM staff WHERE email LIKE ? AND gym_id IS NOT NULL;
            DELETE FROM member_otps WHERE phone IN (SELECT phone FROM members WHERE gym_id IN (SELECT id FROM @gyms))
                OR phone LIKE '+916000%';   -- the tests' "unknown number" range
            DELETE FROM payments WHERE gym_id IN (SELECT id FROM @gyms);
            DELETE FROM pt_sessions WHERE gym_id IN (SELECT id FROM @gyms);
            DELETE FROM pt_packages WHERE gym_id IN (SELECT id FROM @gyms);
            DELETE FROM trainer_invites WHERE gym_id IN (SELECT id FROM @gyms);
            DELETE FROM check_ins WHERE gym_id IN (SELECT id FROM @gyms);
            DELETE FROM leads WHERE gym_id IN (SELECT id FROM @gyms);
            DELETE FROM memberships WHERE gym_id IN (SELECT id FROM @gyms);
            DELETE FROM members WHERE gym_id IN (SELECT id FROM @gyms);
            DELETE FROM plans WHERE gym_id IN (SELECT id FROM @gyms);
            DELETE FROM staff WHERE email LIKE ?;
            DELETE FROM gyms WHERE id IN (SELECT id FROM @gyms);
            """, "%" + DOMAIN, "%" + DOMAIN);
    }
}
