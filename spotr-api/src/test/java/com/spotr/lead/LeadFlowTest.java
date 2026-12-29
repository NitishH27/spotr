package com.spotr.lead;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.spotr.TestAccounts;
import com.spotr.TestAccounts.Owner;
import com.spotr.config.TimeConfig;
import com.spotr.plan.PlanFlowTest;

/** Public gym page, trial requests and the owner's list, against the local SQL Server (PRD-007 §6). */
@SpringBootTest
@AutoConfigureMockMvc
class LeadFlowTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    final LocalDate today = LocalDate.now(TimeConfig.GYM_ZONE);
    /** Each test sends from its own made-up IP, so the per-IP limit never carries over between tests. */
    String ip = randomIp();

    static String randomIp() {
        var r = java.util.concurrent.ThreadLocalRandom.current();
        return "10." + r.nextInt(1, 255) + "." + r.nextInt(1, 255) + "." + r.nextInt(1, 255);
    }

    @AfterEach
    void cleanUp() {
        TestAccounts.cleanUp(jdbc);
    }

    ResultActions trial(String slug, String name, String phone, LocalDate day, String extra) throws Exception {
        return mvc.perform(post("/api/public/gyms/" + slug + "/trials").contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"%s\",\"phone\":\"%s\",\"preferredDate\":\"%s\"%s}".formatted(name, phone, day, extra))
            .with(r -> { r.setRemoteAddr(ip); return r; }));
    }

    @Test
    void publicPageShowsGymAndCurrentPlansOnly() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        mvc.perform(put("/api/app/gym").header("Authorization", owner.bearer()).contentType(MediaType.APPLICATION_JSON)
            .content(TestAccounts.gymJson("Iron House", null, "irongym@okaxis"))).andExpect(status().isOk());
        PlanFlowTest.createPlan(mvc, owner, "quarterly", 3, "MONTHS", 300000);
        PlanFlowTest.createPlan(mvc, owner, "monthly", 1, "MONTHS", 120000);
        String old = PlanFlowTest.createPlan(mvc, owner, "old plan", 1, "MONTHS", 50000);
        mvc.perform(post("/api/app/plans/" + old + "/archive").header("Authorization", owner.bearer()));

        mvc.perform(get("/api/public/gyms/" + owner.slug()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Iron House"))
            .andExpect(jsonPath("$.city").value("Pune"))
            .andExpect(jsonPath("$.openingHours.mon.open").value(true))
            .andExpect(jsonPath("$.plans.length()").value(2))
            .andExpect(jsonPath("$.plans[0].name").value("monthly"))   // cheapest first
            .andExpect(jsonPath("$.upiId").doesNotExist())
            .andExpect(jsonPath("$.checkinCode").doesNotExist())
            .andExpect(jsonPath("$.id").doesNotExist());
        mvc.perform(get("/api/public/gyms/no-such-gym-xyz")).andExpect(status().isNotFound());
    }

    @Test
    void trialRequestsWithSpamGuards() throws Exception {
        Owner owner = TestAccounts.ownerWithGym(mvc, "Iron House");
        String phone = TestAccounts.randomPhone();
        trial(owner.slug(), "Asha", phone, today.plusDays(2), ",\"note\":\"evenings\"").andExpect(status().isCreated());
        mvc.perform(get("/api/app/leads").header("Authorization", owner.bearer()))
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].name").value("Asha"))
            .andExpect(jsonPath("$[0].note").value("evenings"))
            .andExpect(jsonPath("$[0].status").value("NEW"));
        mvc.perform(get("/api/app/leads/summary").header("Authorization", owner.bearer())).andExpect(jsonPath("$.newCount").value(1));

        // honeypot: looks fine, saves nothing
        trial(owner.slug(), "Bot", TestAccounts.randomPhone(), today, ",\"website\":\"http://spam\"").andExpect(status().isCreated());
        mvc.perform(get("/api/app/leads").header("Authorization", owner.bearer())).andExpect(jsonPath("$.length()").value(1));

        // dates: past and > 14 days are refused
        trial(owner.slug(), "Asha", phone, today.minusDays(1), "").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.preferredDate").exists());
        trial(owner.slug(), "Asha", phone, today.plusDays(15), "").andExpect(status().isBadRequest());
        trial(owner.slug(), "A", "12345", today, "").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.name").exists()).andExpect(jsonPath("$.errors.phone").exists());

        // 3 per phone per day
        trial(owner.slug(), "Asha", phone, today, "").andExpect(status().isCreated());
        trial(owner.slug(), "Asha", phone, today, "").andExpect(status().isCreated());
        trial(owner.slug(), "Asha", phone, today, "").andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.detail").value("you've already asked today. the gym will call you soon."));

        // 10 per IP per day, across gyms; another visitor (another IP) is unaffected
        Owner other = TestAccounts.ownerWithGym(mvc, "Gym Two");
        for (int i = 0; i < 7; i++) {   // 3 already saved from this IP above
            trial(other.slug(), "Bot", TestAccounts.randomPhone(), today, "").andExpect(status().isCreated());
        }
        trial(owner.slug(), "Ravi", TestAccounts.randomPhone(), today, "").andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.detail").value("too many requests from this network today. try calling the gym."));
        ip = randomIp();
        trial(owner.slug(), "Ravi", TestAccounts.randomPhone(), today, "").andExpect(status().isCreated());

        trial("no-such-gym-xyz", "Asha", phone, today, "").andExpect(status().isNotFound());
    }

    @Test
    void ownerManagesStatusesTrainersAndOtherGymsCant() throws Exception {
        Owner a = TestAccounts.ownerWithGym(mvc, "Gym A");
        Owner b = TestAccounts.ownerWithGym(mvc, "Gym B");
        trial(a.slug(), "Asha", TestAccounts.randomPhone(), today, "").andExpect(status().isCreated());
        String id = JsonPath.read(mvc.perform(get("/api/app/leads").header("Authorization", a.bearer()))
            .andReturn().getResponse().getContentAsString(), "$[0].id");

        String contacted = "{\"status\":\"CONTACTED\"}";
        mvc.perform(put("/api/app/leads/" + id + "/status").header("Authorization", a.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(contacted))
            .andExpect(jsonPath("$.status").value("CONTACTED"));
        mvc.perform(get("/api/app/leads/summary").header("Authorization", a.bearer())).andExpect(jsonPath("$.newCount").value(0));
        mvc.perform(get("/api/app/leads").header("Authorization", a.bearer())).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(put("/api/app/leads/" + id + "/status").header("Authorization", a.bearer())
            .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"JOINED\"}"));
        mvc.perform(get("/api/app/leads").header("Authorization", a.bearer())).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/app/leads").param("status", "JOINED").header("Authorization", a.bearer()))
            .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/app/leads").param("status", "nope").header("Authorization", a.bearer()))
            .andExpect(status().isBadRequest());

        // gym B sees nothing and can't change it
        mvc.perform(get("/api/app/leads").param("status", "ALL").header("Authorization", b.bearer()))
            .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(put("/api/app/leads/" + id + "/status").header("Authorization", b.bearer())
            .contentType(MediaType.APPLICATION_JSON).content(contacted)).andExpect(status().isNotFound());

        // trainers can't see leads
        String token = JsonPath.read(mvc.perform(post("/api/app/trainers/invites").header("Authorization", a.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Ravi\",\"phone\":\"%s\"}".formatted(TestAccounts.randomPhone())))
            .andReturn().getResponse().getContentAsString(), "$.token");
        String trainer = "Bearer " + TestAccounts.accessToken(mvc.perform(post("/api/auth/staff/accept-invite")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"%s\",\"email\":\"%s\",\"password\":\"password123\"}".formatted(token, TestAccounts.randomEmail())))
            .andReturn().getResponse());
        mvc.perform(get("/api/app/leads").header("Authorization", trainer)).andExpect(status().isForbidden());
        mvc.perform(get("/api/app/leads/summary").header("Authorization", trainer)).andExpect(status().isForbidden());
    }
}
