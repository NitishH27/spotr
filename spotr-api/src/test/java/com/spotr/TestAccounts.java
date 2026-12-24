package com.spotr;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.concurrent.ThreadLocalRandom;

import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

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

    /** Deletes test owners, their gyms and (by cascade) their refresh tokens. */
    public static void cleanUp(JdbcTemplate jdbc) {
        jdbc.update("""
            DECLARE @gyms TABLE (id UNIQUEIDENTIFIER);
            INSERT INTO @gyms SELECT gym_id FROM staff WHERE email LIKE ? AND gym_id IS NOT NULL;
            DELETE FROM staff WHERE email LIKE ?;
            DELETE FROM gyms WHERE id IN (SELECT id FROM @gyms);
            """, "%" + DOMAIN, "%" + DOMAIN);
    }
}
