package com.spotr.memberauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.spotr.TestAccounts;
import com.spotr.TestAccounts.Owner;
import com.spotr.config.TimeConfig;
import com.spotr.plan.PlanFlowTest;

/** Member sign-in with a code, member tokens and /api/me against the local SQL Server (PRD-004 §6). */
@SpringBootTest
@AutoConfigureMockMvc
class MemberAuthFlowTest {

    /** Replaces the dev SMS sender in tests: remembers the last code sent to each number. */
    static class CapturingSms implements SmsSender {
        final Map<String, String> lastCode = new ConcurrentHashMap<>();

        @Override
        public void send(String phone, String message) {
            lastCode.put(phone, message.substring(0, 6));
        }
    }

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        CapturingSms capturingSms() {
            return new CapturingSms();
        }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired CapturingSms sms;

    final LocalDate today = LocalDate.now(TimeConfig.GYM_ZONE);
    /** Each test asks from its own made-up IP, so the per-IP limits never carry over between tests. */
    final String ip = randomIp();

    static String randomIp() {
        var r = java.util.concurrent.ThreadLocalRandom.current();
        return "10." + r.nextInt(1, 255) + "." + r.nextInt(1, 255) + "." + r.nextInt(1, 255);
    }

    @AfterEach
    void cleanUp() {
        TestAccounts.cleanUp(jdbc);
        jdbc.update("DELETE FROM member_otps WHERE request_ip LIKE '10.%'");
    }

    ResultActions requestCode(String phone) throws Exception {
        return requestCode(phone, ip);
    }

    ResultActions requestCode(String phone, String fromIp) throws Exception {
        return mvc.perform(post("/api/auth/member/otp").contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"" + phone + "\"}")
            .with(r -> { r.setRemoteAddr(fromIp); return r; }));
    }

    ResultActions verify(String phone, String code, String memberId) throws Exception {
        String extra = memberId == null ? "" : ",\"memberId\":\"" + memberId + "\"";
        return mvc.perform(post("/api/auth/member/verify").contentType(MediaType.APPLICATION_JSON)
            .content("{\"phone\":\"%s\",\"code\":\"%s\"%s}".formatted(phone, code, extra)));
    }

    /** Lets the next code request through the 30-second gap by ageing this number's codes. */
    void ageCodes(String e164, int seconds) {
        jdbc.update("UPDATE member_otps SET created_at = DATEADD(second, ?, created_at) WHERE phone = ?", -seconds, e164);
    }

    String addMember(Owner owner, String phone, String planId) throws Exception {
        String membership = planId == null ? "" : ",\"membership\":{\"planId\":\"" + planId + "\"}";
        String body = mvc.perform(post("/api/app/members").header("Authorization", owner.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Asha Patel\",\"phone\":\"" + phone + "\"" + membership + "}"))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    @Test
    void signInWithACodeThenSeeMyPage() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String monthly = PlanFlowTest.createPlan(mvc, owner, "monthly", 1, "MONTHS", 120000);
        String phone = TestAccounts.randomPhone();
        addMember(owner, phone, monthly);

        requestCode(phone.substring(0, 5) + " " + phone.substring(5))   // "98765 43210": spaces are normalised
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.message").value("if this number is registered with a gym, a code is on its way"));
        String code = sms.lastCode.get("+91" + phone);
        assertThat(code).matches("\\d{6}");
        assertThat(jdbc.queryForObject("SELECT code_hash FROM member_otps WHERE phone = ?", String.class, "+91" + phone))
            .hasSize(64).doesNotContain(code);

        MockHttpServletResponse res = verify(phone, code, null)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.member.gymName").value("Iron House"))
            .andExpect(cookie().httpOnly(MemberAuthController.COOKIE, true))
            .andExpect(cookie().path(MemberAuthController.COOKIE, "/api/auth/member"))
            .andReturn().getResponse();
        String token = JsonPath.read(res.getContentAsString(), "$.accessToken");

        mvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Asha Patel"))
            .andExpect(jsonPath("$.gym.name").value("Iron House"))
            .andExpect(jsonPath("$.status").value("ACTIVE"))
            .andExpect(jsonPath("$.latest.balanceMinor").value(120000))
            .andExpect(jsonPath("$.renewMinor").isEmpty());
        // a member token can't open owner screens, and an owner token can't open member pages
        mvc.perform(get("/api/app/me").header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
        mvc.perform(get("/api/me").header("Authorization", owner.bearer())).andExpect(status().isForbidden());

        // the code was used up
        verify(phone, code, null).andExpect(status().isUnauthorized());

        // refresh rotates; old cookie dies; logout ends this device
        Cookie first = res.getCookie(MemberAuthController.COOKIE);
        Cookie second = mvc.perform(post("/api/auth/member/refresh").cookie(first)).andExpect(status().isOk())
            .andReturn().getResponse().getCookie(MemberAuthController.COOKIE);
        mvc.perform(post("/api/auth/member/refresh").cookie(first)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/member/logout").cookie(second)).andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/member/refresh").cookie(second)).andExpect(status().isUnauthorized());
    }

    @Test
    void unknownNumbersGetTheSameAnswerAndNoSms() throws Exception {
        requestCode("6000012345").andExpect(status().isAccepted())
            .andExpect(jsonPath("$.message").value("if this number is registered with a gym, a code is on its way"));
        assertThat(sms.lastCode).doesNotContainKey("+916000012345");
        requestCode("12345").andExpect(status().isBadRequest());
    }

    @Test
    void limitsOnRequestsAndTries() throws Exception {
        String phone = "6000054321";
        String e164 = "+91" + phone;
        requestCode(phone).andExpect(status().isAccepted());
        requestCode(phone).andExpect(status().isTooManyRequests());
        for (int i = 0; i < 4; i++) {
            ageCodes(e164, 31);
            requestCode(phone).andExpect(status().isAccepted());
        }
        ageCodes(e164, 31);
        requestCode(phone).andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.detail").value("too many codes for this number. try again in an hour"));

        // five wrong tries burn the code, even for the right one afterwards
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String member = TestAccounts.randomPhone();
        addMember(owner, member, null);
        requestCode(member);
        String code = sms.lastCode.get("+91" + member);
        String wrong = code.equals("000000") ? "111111" : "000000";
        for (int i = 0; i < 5; i++) {
            verify(member, wrong, null).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(MemberAuthService.WRONG_CODE));
        }
        verify(member, code, null).andExpect(status().isUnauthorized());

        // an expired code doesn't work
        ageCodes("+91" + member, 31);
        requestCode(member);
        String fresh = sms.lastCode.get("+91" + member);
        jdbc.update("UPDATE member_otps SET expires_at = DATEADD(minute, -1, SYSUTCDATETIME()) WHERE phone = ?", "+91" + member);
        verify(member, fresh, null).andExpect(status().isUnauthorized());
    }

    @Test
    void someoneElseAskingForMyNumberCantLockMeOut() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String phone = TestAccounts.randomPhone();
        String e164 = "+91" + phone;
        addMember(owner, phone, null);
        String attacker = randomIp();

        // I ask for a code, then a stranger asks for my number again and again from another IP
        requestCode(phone).andExpect(status().isAccepted());
        String mine = sms.lastCode.get(e164);
        for (int i = 0; i < 5; i++) {
            ageCodes(e164, 31);
            requestCode(phone, attacker).andExpect(status().isAccepted());
        }
        requestCode(phone, attacker).andExpect(status().isTooManyRequests());   // the stranger hits their own limit
        assertThat(sms.lastCode.get(e164)).isNotNull();

        // my code still works, even though 5 newer codes exist
        verify(phone, mine, null).andExpect(status().isOk());
        // and I can still ask for a new one from my own IP
        ageCodes(e164, 31);
        requestCode(phone).andExpect(status().isAccepted());
    }

    @Test
    void oneIpCantSprayNumbersAndOneNumberHasACostCap() throws Exception {
        String sprayer = randomIp();
        for (int i = 0; i < 20; i++) {
            requestCode(TestAccounts.randomPhone(), sprayer).andExpect(status().isAccepted());
        }
        requestCode(TestAccounts.randomPhone(), sprayer).andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.detail").value("too many codes asked from this network. try again in an hour"));

        // 15 codes an hour for one number, however many IPs ask
        String phone = TestAccounts.randomPhone();
        for (int i = 0; i < 15; i++) {
            requestCode(phone, randomIp()).andExpect(status().isAccepted());
        }
        requestCode(phone, randomIp()).andExpect(status().isTooManyRequests());
        jdbc.update("DELETE FROM member_otps WHERE phone = ?", "+91" + phone);
    }

    @Test
    void parallelWrongGuessesStillBurnTheCode() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String member = TestAccounts.randomPhone();
        addMember(owner, member, null);
        requestCode(member);
        String code = sms.lastCode.get("+91" + member);
        String wrong = code.equals("000000") ? "111111" : "000000";
        var pool = java.util.concurrent.Executors.newFixedThreadPool(20);
        var tries = new java.util.ArrayList<java.util.concurrent.Future<Integer>>();
        for (int i = 0; i < 20; i++) {
            tries.add(pool.submit(() -> verify(member, wrong, null).andReturn().getResponse().getStatus()));
        }
        for (var t : tries) {
            assertThat(t.get()).isEqualTo(401);
        }
        pool.shutdown();
        Integer attempts = jdbc.queryForObject("SELECT attempts FROM member_otps WHERE phone = ?", Integer.class, "+91" + member);
        assertThat(attempts).isLessThanOrEqualTo(5);
        verify(member, code, null).andExpect(status().isUnauthorized());
    }

    @Test
    void oneNumberAtTwoGymsChoosesAGym() throws Exception {
        Owner a = TestAccounts.ownerWithGym(mvc, "Gym A");
        Owner b = TestAccounts.ownerWithGym(mvc, "Gym B");
        String phone = TestAccounts.randomPhone();
        addMember(a, phone, null);
        String atB = addMember(b, phone, null);
        requestCode(phone);
        String code = sms.lastCode.get("+91" + phone);

        verify(phone, code, null).andExpect(status().isOk())
            .andExpect(jsonPath("$.choices.length()").value(2))
            .andExpect(jsonPath("$.accessToken").doesNotExist());
        String token = JsonPath.read(verify(phone, code, atB).andExpect(status().isOk())   // code still valid
            .andExpect(jsonPath("$.member.gymName").value("Gym B"))
            .andReturn().getResponse().getContentAsString(), "$.accessToken");
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
            .andExpect(jsonPath("$.gym.name").value("Gym B"));
    }

    @Test
    void archivedMembersCantSignIn() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String phone = TestAccounts.randomPhone();
        String memberId = addMember(owner, phone, null);
        requestCode(phone);
        MockHttpServletResponse res = verify(phone, sms.lastCode.get("+91" + phone), null).andReturn().getResponse();
        Cookie cookie = res.getCookie(MemberAuthController.COOKIE);

        mvc.perform(post("/api/app/members/" + memberId + "/archive").header("Authorization", owner.bearer()));
        mvc.perform(post("/api/auth/member/refresh").cookie(cookie)).andExpect(status().isUnauthorized());
        ageCodes("+91" + phone, 31);
        requestCode(phone).andExpect(status().isAccepted());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM member_otps WHERE phone = ?", Integer.class, "+91" + phone)).isEqualTo(2);
    }

    @Test
    void renewAmountWhenThePlanHasEnded() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String monthly = PlanFlowTest.createPlan(mvc, owner, "monthly", 1, "MONTHS", 120000);
        String phone = TestAccounts.randomPhone();
        mvc.perform(post("/api/app/members").header("Authorization", owner.bearer()).contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"name":"Old Member","phone":"%s","membership":{"planId":"%s","startDate":"%s",
                 "payment":{"amountMinor":120000,"method":"CASH"}}}""".formatted(phone, monthly, today.minusMonths(3))));
        // the gym raised the price since: renewal uses today's price
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/app/plans/" + monthly)
            .header("Authorization", owner.bearer()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"monthly\",\"durationCount\":1,\"durationUnit\":\"MONTHS\",\"priceMinor\":140000}"));
        requestCode(phone);
        String token = JsonPath.read(verify(phone, sms.lastCode.get("+91" + phone), null).andReturn().getResponse().getContentAsString(), "$.accessToken");
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
            .andExpect(jsonPath("$.status").value("EXPIRED"))
            .andExpect(jsonPath("$.renewMinor").value(140000))
            .andExpect(jsonPath("$.payments[0].amountMinor").value(120000))
            .andExpect(jsonPath("$.payments[0].planName").value("monthly"));
    }
}
