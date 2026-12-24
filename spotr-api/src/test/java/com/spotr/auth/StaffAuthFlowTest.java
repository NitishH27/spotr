package com.spotr.auth;

import static com.spotr.TestAccounts.randomEmail;
import static com.spotr.TestAccounts.randomPhone;
import static com.spotr.TestAccounts.signupJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import jakarta.servlet.http.Cookie;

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

/** End-to-end auth against the local SQL Server (PRD-001 §5.1–5.6, §6). */
@SpringBootTest
@AutoConfigureMockMvc
class StaffAuthFlowTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @AfterEach
    void cleanUp() {
        TestAccounts.cleanUp(jdbc);
    }

    private static Cookie refreshCookie(MockHttpServletResponse res) {
        return res.getCookie(StaffAuthController.COOKIE);
    }

    @Test
    void signupReturnsTokenAndSecureCookie() throws Exception {
        String email = randomEmail();
        mvc.perform(post("/api/auth/staff/signup").contentType(MediaType.APPLICATION_JSON)
                .content(signupJson(email.toUpperCase(), "98765 " + randomPhone().substring(5), "password123")))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.accessToken").isString())
            .andExpect(jsonPath("$.staff.email").value(email))
            .andExpect(jsonPath("$.staff.role").value("OWNER"))
            .andExpect(jsonPath("$.staff.passwordHash").doesNotExist())
            .andExpect(cookie().httpOnly(StaffAuthController.COOKIE, true))
            .andExpect(cookie().secure(StaffAuthController.COOKIE, true))
            .andExpect(cookie().path(StaffAuthController.COOKIE, "/api/auth"))
            .andExpect(cookie().sameSite(StaffAuthController.COOKIE, "Strict"));
    }

    @Test
    void duplicateEmailInAnyCaseOrDuplicatePhoneIs409() throws Exception {
        String email = randomEmail();
        String phone = randomPhone();
        mvc.perform(post("/api/auth/staff/signup").contentType(MediaType.APPLICATION_JSON)
            .content(signupJson(email, phone, "password123"))).andExpect(status().isCreated());

        mvc.perform(post("/api/auth/staff/signup").contentType(MediaType.APPLICATION_JSON)
                .content(signupJson(email.toUpperCase(), randomPhone(), "password123")))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errors.email").value("an account with this email already exists"));

        mvc.perform(post("/api/auth/staff/signup").contentType(MediaType.APPLICATION_JSON)
                .content(signupJson(randomEmail(), "+91" + phone, "password123")))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errors.phone").value("this number is already on another account"));
    }

    @Test
    void shortPasswordIsRejectedWithFieldError() throws Exception {
        mvc.perform(post("/api/auth/staff/signup").contentType(MediaType.APPLICATION_JSON)
                .content(signupJson(randomEmail(), randomPhone(), "1234567")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.password").value("use 8 to 72 characters"));
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveTheSameAnswer() throws Exception {
        String email = randomEmail();
        mvc.perform(post("/api/auth/staff/signup").contentType(MediaType.APPLICATION_JSON)
            .content(signupJson(email, randomPhone(), "password123"))).andExpect(status().isCreated());

        String wrongPassword = mvc.perform(post("/api/auth/staff/signin").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"nope-nope\"}".formatted(email)))
            .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        String unknownEmail = mvc.perform(post("/api/auth/staff/signin").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"nope-nope\"}".formatted(randomEmail())))
            .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();

        assertThat(wrongPassword).isEqualTo(unknownEmail).contains(StaffAuthService.WRONG_CREDENTIALS);

        mvc.perform(post("/api/auth/staff/signin").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"password123\"}".formatted(email.toUpperCase())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").isString());
    }

    @Test
    void refreshRotatesAndTheOldTokenStopsWorking() throws Exception {
        Cookie first = refreshCookie(TestAccounts.signup(mvc));

        MockHttpServletResponse refreshed = mvc.perform(post("/api/auth/staff/refresh").cookie(first))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").isString())
            .andReturn().getResponse();
        Cookie second = refreshCookie(refreshed);
        assertThat(second.getValue()).isNotEqualTo(first.getValue());

        mvc.perform(post("/api/auth/staff/refresh").cookie(first)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/staff/refresh").cookie(second)).andExpect(status().isOk());
    }

    @Test
    void logoutOnOneDeviceLeavesTheOtherSignedIn() throws Exception {
        String email = randomEmail();
        mvc.perform(post("/api/auth/staff/signup").contentType(MediaType.APPLICATION_JSON)
            .content(signupJson(email, randomPhone(), "password123"))).andExpect(status().isCreated());
        String signin = "{\"email\":\"%s\",\"password\":\"password123\"}".formatted(email);
        Cookie deviceA = refreshCookie(mvc.perform(post("/api/auth/staff/signin")
            .contentType(MediaType.APPLICATION_JSON).content(signin)).andReturn().getResponse());
        Cookie deviceB = refreshCookie(mvc.perform(post("/api/auth/staff/signin")
            .contentType(MediaType.APPLICATION_JSON).content(signin)).andReturn().getResponse());

        mvc.perform(post("/api/auth/staff/logout").cookie(deviceA))
            .andExpect(status().isNoContent())
            .andExpect(cookie().maxAge(StaffAuthController.COOKIE, 0));

        mvc.perform(post("/api/auth/staff/refresh").cookie(deviceA)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/staff/refresh").cookie(deviceB)).andExpect(status().isOk());
    }

    @Test
    void refreshWithoutCookieIs401() throws Exception {
        mvc.perform(post("/api/auth/staff/refresh")).andExpect(status().isUnauthorized());
    }

    @Test
    void databaseHoldsOnlyHashes() throws Exception {
        String email = randomEmail();
        MockHttpServletResponse res = mvc.perform(post("/api/auth/staff/signup").contentType(MediaType.APPLICATION_JSON)
            .content(signupJson(email, randomPhone(), "password123"))).andReturn().getResponse();
        String rawToken = refreshCookie(res).getValue();

        String passwordHash = jdbc.queryForObject("SELECT password_hash FROM staff WHERE email = ?", String.class, email);
        assertThat(passwordHash).startsWith("$2").doesNotContain("password123");

        List<String> tokenHashes = jdbc.queryForList("""
            SELECT t.token_hash FROM staff_refresh_tokens t JOIN staff s ON s.id = t.staff_id WHERE s.email = ?""",
            String.class, email);
        assertThat(tokenHashes).singleElement()
            .isEqualTo(RefreshTokenService.hash(rawToken))
            .isNotEqualTo(rawToken);
    }

    @Test
    void appRoutesNeedAToken() throws Exception {
        mvc.perform(get("/api/app/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/app/me").header("Authorization", "Bearer not-a-jwt")).andExpect(status().isUnauthorized());
    }
}
